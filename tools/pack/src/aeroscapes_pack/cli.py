"""Command-line boundary: arguments, progress and expected error presentation."""

import argparse
import sys
import tempfile
from collections.abc import Sequence
from pathlib import Path

from aeroscapes_pack.artifacts import REQUIRED_DATA, audit_jars, fetch_artifacts
from aeroscapes_pack.data import PackError
from aeroscapes_pack.errors import EXPECTED_ERRORS, error_message
from aeroscapes_pack.files import digest
from aeroscapes_pack.local_client_zip import build_local_client_zip
from aeroscapes_pack.models import Artifact, Project, load_artifacts
from aeroscapes_pack.pack import SourcePack, check_project, verify_mrpack
from aeroscapes_pack.release import archive_fingerprint
from aeroscapes_pack.release_client_zip import build_release_zip
from aeroscapes_pack.runtime import install_server, packwiz, run_packwiz
from aeroscapes_pack.seed_map import generate as generate_seed_map
from aeroscapes_pack.source_archive import write_source_archive


class Options(argparse.Namespace):
    command: str
    layer: str
    root: Path | None = None
    target: Path | None = None
    java: str | None = None
    directory: Path | None = None
    fetch: bool = False
    file: Path | None = None
    client_format: str = "game-directory"


def arguments(argv: Sequence[str] | None) -> Options:
    parser = argparse.ArgumentParser(description="Build and verify pinned modpack sources")
    parser.add_argument("--root", type=Path, help="Project root (otherwise discover from cwd)")
    commands = parser.add_subparsers(dest="command", required=True)
    for name in ("bootstrap", "refresh", "check", "build", "source-archive"):
        commands.add_parser(name)
    seed_map = commands.add_parser("seed-map", help="Rebuild a seed-map profile from a survey")
    seed_map.add_argument("layer", choices=("structures", "biomes"))
    seed_map.add_argument("--directory", type=Path, required=True)
    seed_map.add_argument("--target", type=Path, required=True)
    server = commands.add_parser("test-server", help="Install a disposable loopback data test")
    server.add_argument("--target", type=Path, required=True)
    server.add_argument("--java")
    audit = commands.add_parser("audit", help="Verify artifacts and declared JAR dependencies")
    location = audit.add_mutually_exclusive_group(required=True)
    location.add_argument("--directory", type=Path)
    location.add_argument("--fetch", action="store_true")
    exported = commands.add_parser("verify-mrpack", help="Compare an export with source locks")
    exported.add_argument("file", type=Path)
    commands.add_parser("build-release-client-zip", help="Build the selected public client ZIP")
    client_zip = commands.add_parser(
        "local-client-zip", help="Build a ZIP for a local client install"
    )
    client_zip.add_argument(
        "--format", dest="client_format", choices=("game-directory", "curseforge")
    )
    client_zip.set_defaults(client_format="game-directory")
    client_zip.add_argument("--output", dest="file", type=Path, required=True)
    options = Options()
    parser.parse_args(argv, namespace=options)
    return options


def summary(source: SourcePack) -> str:
    return (
        f"OK: lock hashes, data syntax, {len(source.dependencies)} exact artifacts "
        "and dependency closure"
    )


def build(project: Project, source: SourcePack) -> None:
    output = project.root / "dist" / f"aeroscapes-reimagine-{source.manifest.version}.mrpack"
    output.parent.mkdir(exist_ok=True)
    artifacts = load_artifacts(project)
    directory = fetch_artifacts(project, source)
    audit_installations(directory, artifacts, source)
    checksum_path = output.with_suffix(".mrpack.sha256")
    with tempfile.TemporaryDirectory(dir=output.parent, prefix=".build-") as scratch:
        candidate = Path(scratch) / output.name
        domain_flag = f"--restrictDomains={str(source.manifest.restrict_export_domains).lower()}"
        print(
            run_packwiz(project, "modrinth", "export", domain_flag, "--output", str(candidate)),
            end="",
        )
        verify_mrpack(candidate, source, artifacts)
        fingerprint = archive_fingerprint(candidate)
        checksum = digest(candidate)
        staged_checksum = candidate.with_suffix(".mrpack.sha256")
        staged_checksum.write_text(f"{checksum}  {output.name}\n", encoding="utf-8")
        # On publication failure a missing checksum is safer than a stale one.
        checksum_path.unlink(missing_ok=True)
        candidate.replace(output)
        staged_checksum.replace(checksum_path)
    print(f"Built: {output}\nSHA-256: {checksum}\nContent SHA-256: {fingerprint}")


def execute(options: Options, project: Project) -> None:
    if options.command == "seed-map":
        if options.directory is None or options.target is None:
            raise PackError("Provide --directory and --target")
        generate_seed_map(options.directory, options.target, options.layer)
        return
    if options.command == "source-archive":
        print(f"Corresponding source: {write_source_archive(project)}")
        return
    if options.command == "bootstrap":
        print(packwiz(project))
        return
    if options.command == "refresh":
        print(run_packwiz(project, "refresh"), end="")
    source = check_project(project)
    print(summary(source))
    match options.command:
        case "build":
            build(project, source)
        case "build-release-client-zip":
            archive = build_release_zip(project, source)
            if archive is not None:
                print(f"Verified release client ZIP: {archive}")
        case "test-server" if options.target is not None:
            target = install_server(project, options.target, options.java)
            print(
                f"Server installed: {target}\n"
                "Owner EULA acceptance is required before a full launch."
            )
        case "audit":
            audit(project, source, options)
        case "verify-mrpack" if options.file is not None:
            artifacts = load_artifacts(project)
            verify_mrpack(options.file, source, artifacts)
            print(
                f"OK: exported archive, {len(source.dependencies)} dependencies "
                f"and {len(source.overrides)} exact overrides"
            )
        case "local-client-zip" if options.file is not None:
            output = options.file.expanduser().absolute()
            build_local_client_zip(
                project, source, output, curseforge=options.client_format == "curseforge"
            )
            print(f"Built local client ZIP: {output}\nSHA-256: {digest(output)}")


def audit_installations(
    directory: Path, artifacts: tuple[Artifact, ...], source: SourcePack
) -> dict[str, int]:
    return audit_jars(
        directory,
        artifacts,
        source.overrides,
        manifest=source.manifest,
        required_datapacks=frozenset(
            dependency.filename
            for path, dependency in source.dependencies.items()
            if path.startswith(REQUIRED_DATA)
        ),
    )


def audit(project: Project, source: SourcePack, options: Options) -> None:
    directory = fetch_artifacts(project, source) if options.fetch else options.directory
    if directory is None:
        raise PackError("Choose --directory or --fetch")
    artifacts = load_artifacts(project)
    for side, count in audit_installations(directory, artifacts, source).items():
        print(f"OK: {side}: {count} declared mod IDs including bundled libraries")
    print(
        "Verified artifact hashes, required dependencies, NeoForge ranges and "
        "Immersive Enchanting cost coverage. "
        "other version ranges remain launch checks."
    )


def main(argv: Sequence[str] | None = None) -> int:
    try:
        options = arguments(argv)
        project = (
            Project(options.root.expanduser().resolve())
            if options.root
            else Project.discover(Path.cwd())
        )
        execute(options, project)
    except EXPECTED_ERRORS as error:
        print(error_message(error), file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        return 130
    return 0
