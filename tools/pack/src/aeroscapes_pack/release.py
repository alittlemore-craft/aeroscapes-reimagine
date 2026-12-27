"""Fingerprint exported pack content independently of ZIP metadata."""

import hashlib
import json
import zipfile
from pathlib import Path

from aeroscapes_pack.data import PackError, array, field, json_value, table

DOCS_SITE = "https://alittlemore-craft.github.io/docs/"


def archive_fingerprint(path: Path) -> str:
    with zipfile.ZipFile(path) as archive:
        entries = [entry for entry in archive.infolist() if not entry.is_dir()]
        names = [entry.filename for entry in entries]
        if len(names) != len(set(names)):
            raise PackError("Archive contains duplicate paths")
        if "modrinth.index.json" not in names:
            raise PackError("Archive is missing modrinth.index.json")
        manifest = table(
            json_value(archive.read("modrinth.index.json"), "archive manifest"), "archive manifest"
        )
        files = [
            table(item, "archive manifest file")
            for item in array(manifest.get("files"), "archive manifest files")
        ]
        paths = [field(item, "path", "archive manifest file") for item in files]
        if len(paths) != len(set(paths)):
            raise PackError("Archive manifest has duplicate paths")
        manifest["files"] = sorted(
            files, key=lambda item: field(item, "path", "archive manifest file")
        )
        hasher = hashlib.sha256()
        for name in sorted(names):
            contents = (
                json.dumps(
                    manifest, sort_keys=True, separators=(",", ":"), ensure_ascii=False
                ).encode("utf-8")
                if name == "modrinth.index.json"
                else archive.read(name)
            )
            encoded_name = name.encode("utf-8")
            hasher.update(len(encoded_name).to_bytes(8, "big"))
            hasher.update(encoded_name)
            hasher.update(len(contents).to_bytes(8, "big"))
            hasher.update(contents)
        return hasher.hexdigest()


def version_key(value: str) -> tuple[int, int, int, tuple[tuple[int, int, str], ...]]:
    """Return SemVer precedence; build metadata is excluded to avoid ambiguous releases."""
    import re

    match = re.fullmatch(
        r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?",
        value,
    )
    if match is None:
        raise PackError(f"Invalid release version: {value}")
    identifiers: list[tuple[int, int, str]] = []
    if match[4]:
        for part in match[4].split("."):
            if part.isdigit():
                if len(part) > 1 and part.startswith("0"):
                    raise PackError(f"Invalid release version: {value}")
                identifiers.append((0, int(part), ""))
            else:
                identifiers.append((1, 0, part))
    else:
        identifiers.append((2, 0, ""))
    return int(match[1]), int(match[2]), int(match[3]), tuple(identifiers)


def changelog_section(source: str, version: str) -> str:
    """Extract the version's player-facing content, retaining subsection headings."""
    import re

    version_key(version)
    base = version.split("-", 1)[0]
    headings = list(re.finditer(r"(?m)^(#{2,3})[ \t]+(\S+)[^\r\n]*", source))
    matches = [index for index, heading in enumerate(headings) if heading[2] == base]
    if len(matches) != 1:
        raise PackError(f"Expected exactly one changelog section for {base}")
    index = matches[0]
    heading = headings[index]
    end = next(
        (
            following.start()
            for following in headings[index + 1 :]
            if len(following[1]) <= len(heading[1])
            or re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", following[2])
        ),
        len(source),
    )
    contents = source[heading.end() : end].strip()
    if not contents:
        raise PackError(f"Empty changelog section for {base}")
    return contents


def release_changelog_sections(root: Path, version: str) -> tuple[str, str]:
    english = root / "CHANGELOG.md"
    russian = root / "CHANGELOG.ru.md"
    if not english.exists() and not russian.exists():
        # The publisher can still consume a checked snapshot from before the site moved.
        english = root / "docs/en/changelog.md"
        russian = root / "docs/ru/changelog.md"
    return (
        changelog_section(english.read_text(encoding="utf-8"), version),
        changelog_section(russian.read_text(encoding="utf-8"), version),
    )


def release_media(root: Path, version: str) -> str:
    """Render only the media selected for this exact checked version."""
    import re

    version_key(version)
    pointer = root / "tools/pack/release-media" / f"{version}.txt"
    if not pointer.exists():
        return ""
    lines = pointer.read_text(encoding="utf-8").splitlines()
    if len(lines) not in (2, 3):
        raise PackError(f"Expected image URL, alt text and optional gallery anchor in {pointer}")
    image, alt, *video = lines
    if not re.fullmatch(
        r"https://raw\.githubusercontent\.com/alittlemore-craft/[a-z0-9-]+/[0-9a-f]{40}/"
        r"(?:[\w-]+/)*[\w-]+\.(?:png|jpe?g|webp)",
        image,
    ):
        raise PackError(f"Expected a project image pinned to a full commit in {pointer}")
    if not alt.strip() or not re.fullmatch(r"[\w ,.'’·-]+", alt):
        raise PackError(f"Expected plain image alt text in {pointer}")
    english = f"{DOCS_SITE}en/changelog/#release-{version}"
    russian = f"{DOCS_SITE}ru/changelog/#release-{version}"
    links = f"[Release highlights]({english}) · [Обзор версии]({russian})"
    if video:
        if not re.fullmatch(r"[a-z0-9-]+", video[0]):
            raise PackError(f"Invalid gallery anchor in {pointer}")
        links += f" · [Video]({DOCS_SITE}en/gallery/#{video[0]})"
        links += f" · [Видео]({DOCS_SITE}ru/gallery/#{video[0]})"
    return f"[![{alt}]({image})]({english})\n\n{links}\n\n"


def release_decision(version: str, published: tuple[str, ...], matches: bool | None) -> str:
    """Require a strictly newer version or unchanged content for an existing release."""
    key = version_key(version)
    if version in published:
        if matches is not True:
            raise PackError(f"Content of published {version} changed; increase the pack version")
        return "skip"
    if matches is not None:
        raise PackError(f"Unexpected existing content for unpublished version {version}")
    previous_major = max((version_key(item)[0] for item in published if "-" not in item), default=0)
    if key[0] > previous_major + 1:
        raise PackError(
            f"New major version {key[0]} requires a published stable release "
            f"of major version {key[0] - 1}; latest stable major is {previous_major}"
        )
    if published and key <= max(version_key(item) for item in published):
        raise PackError(f"New version {version} must be higher than every published version")
    return "create"


def require_release_title(*, version: str, title: str) -> None:
    """Require an exact plain pack version token in the integration's title."""
    import re

    version_key(version)
    if "-" in version:
        raise PackError("Pack releases require a plain major.minor.patch version")
    if not re.search(rf"(?<![\w.+-])v?{re.escape(version)}(?![\w.+-])", title):
        raise PackError(
            f"Integration title must contain the exact pack version {version}; "
            f"use a title such as 'feat: [{version}] atmosphere'"
        )
