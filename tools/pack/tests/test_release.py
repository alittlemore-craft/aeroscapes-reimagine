"""Release content identity ignores incidental ZIP metadata."""

import hashlib
import json
import zipfile
from pathlib import Path

import pytest

from aeroscapes_pack.data import PackError
from aeroscapes_pack.release import archive_fingerprint


def archive(path: Path, entries: list[tuple[str, bytes]], year: int = 2020) -> None:
    with zipfile.ZipFile(path, "w") as output:
        for name, contents in entries:
            info = zipfile.ZipInfo(name, (year, 1, 1, 0, 0, 0))
            output.writestr(info, contents)


def test_archive_identity_ignores_zip_metadata_and_manifest_format(tmp_path: Path) -> None:
    one = tmp_path / "one.mrpack"
    two = tmp_path / "two.mrpack"
    manifest = {"name": "Pack", "files": [{"path": "a"}, {"path": "b"}]}
    archive(one, [("modrinth.index.json", json.dumps(manifest).encode()), ("overrides/x", b"x")])
    manifest["files"].reverse()
    archive(
        two,
        [("overrides/x", b"x"), ("modrinth.index.json", json.dumps(manifest, indent=2).encode())],
        2024,
    )
    assert archive_fingerprint(one) == archive_fingerprint(two)
    archive(two, [("overrides/x", b"y"), ("modrinth.index.json", json.dumps(manifest).encode())])
    assert archive_fingerprint(one) != archive_fingerprint(two)


def test_archive_rejects_duplicate_paths(tmp_path: Path) -> None:
    path = tmp_path / "duplicate.mrpack"
    with pytest.warns(UserWarning, match="Duplicate name"):
        archive(path, [("modrinth.index.json", b"{}"), ("x", b"1"), ("x", b"2")])
    with pytest.raises(PackError, match="duplicate"):
        archive_fingerprint(path)


def test_version_order_and_invalid_version() -> None:
    from aeroscapes_pack.release import version_key

    assert version_key("0.1.0-test.9") < version_key("0.1.0-test.10")
    assert version_key("0.1.0-test.10") < version_key("0.1.0") < version_key("0.1.1-alpha")
    for value in ("01.0.0", "1.0.0-test.01", "1.0", "1.0.0+build"):
        with pytest.raises(PackError, match="version"):
            version_key(value)


def test_changelog_extracts_version_for_both_stable_and_prerelease() -> None:
    from aeroscapes_pack.release import changelog_section

    source = "---\ntitle: Test\n---\n\n## 0.2.0\n\n- New thing\n\n## 0.1.0\n\n- Old thing\n"
    assert changelog_section(source, "0.2.0-test.2") == "- New thing"
    assert changelog_section(source, "0.2.0") == "- New thing"
    with pytest.raises(PackError, match="changelog"):
        changelog_section(source, "0.3.0")


def test_changelog_extracts_only_the_requested_release_in_a_stage() -> None:
    from aeroscapes_pack.release import changelog_section

    source = (
        "## 0.3.0\n\n### 0.2.1\n\n- Work toward the next stage\n\n"
        "## 0.2.0\n\n### Atmosphere\n\n- Stage changes\n\n"
        "### 0.1.2\n\n- Second patch\n\n#### Animations\n\n- Patch detail\n\n"
        "### 0.1.1\n\n- First patch\n\n## 0.1.0\n\n- Initial release\n"
    )

    second_patch = "- Second patch\n\n#### Animations\n\n- Patch detail"
    assert changelog_section(source, "0.2.1") == "- Work toward the next stage"
    assert changelog_section(source, "0.2.0") == "### Atmosphere\n\n- Stage changes"
    assert changelog_section(source, "0.1.2") == second_patch
    assert changelog_section(source, "0.1.1") == "- First patch"
    with pytest.raises(PackError, match="Empty changelog section for 0.3.0"):
        changelog_section(source, "0.3.0")


def test_release_decision_rejects_reused_version_changes_and_downgrades() -> None:
    from aeroscapes_pack.release import release_decision

    assert release_decision("0.2.0", (), None) == "create"
    assert release_decision("0.2.0", ("0.1.0",), None) == "create"
    assert release_decision("0.2.0", ("0.2.0",), True) == "skip"
    with pytest.raises(PackError, match="increase"):
        release_decision("0.2.0", ("0.2.0",), False)
    with pytest.raises(PackError, match="higher"):
        release_decision("0.1.0", ("0.2.0",), None)
    with pytest.raises(PackError, match="higher"):
        release_decision("0.2.0-test.1", ("0.2.0",), None)


@pytest.mark.parametrize(
    ("version", "published"),
    [
        ("5.0.0", ("0.4.6",)),
        ("5.1.0", ("0.4.6",)),
        ("2.0.0", ()),
        ("2.0.0-alpha", ("1.0.0-beta",)),
    ],
)
def test_release_rejects_skipped_major_versions(version: str, published: tuple[str, ...]) -> None:
    from aeroscapes_pack.release import release_decision

    with pytest.raises(PackError, match="major"):
        release_decision(version, published, None)


def test_release_allows_the_next_major_after_a_stable_predecessor() -> None:
    from aeroscapes_pack.release import release_decision

    assert release_decision("1.0.0", ("0.4.6",), None) == "create"
    assert release_decision("5.0.0", ("4.0.0",), None) == "create"
    with pytest.raises(PackError, match="major"):
        release_decision("5.0.0", ("3.9.9", "4.0.0-beta"), None)


def test_release_recovers_draft_without_replacing_verified_asset(tmp_path: Path) -> None:
    from aeroscapes_pack.github_release import Release, publish_release

    class Store:
        def __init__(self) -> None:
            self.release: Release | None = None
            self.tag: str | None = None
            self.assets: dict[str, bytes] = {}
            self.uploads: list[str] = []

        def releases(self) -> tuple[Release, ...]:
            return (self.release,) if self.release else ()

        def tag_commit(self, _tag: str) -> str | None:
            return self.tag

        def create_tag(self, _tag: str, commit: str) -> None:
            self.tag = commit

        def create_draft(self, tag: str, _body: str, prerelease: bool, commit: str) -> Release:
            self.release = Release(1, tag, True, prerelease, commit)
            return self.release

        def asset(self, _release: Release, name: str) -> bytes | None:
            return self.assets.get(name)

        def upload(self, _release: Release, name: str, content: bytes) -> None:
            assert name not in self.assets
            self.uploads.append(name)
            self.assets[name] = content

        def asset_digest(self, release: Release, name: str) -> str | None:
            content = self.asset(release, name)
            return None if content is None else hashlib.sha256(content).hexdigest()

        def upload_file(self, release: Release, path: Path, sha256: str) -> None:
            content = path.read_bytes()
            assert hashlib.sha256(content).hexdigest() == sha256
            self.upload(release, path.name, content)

        def publish(self, release: Release) -> None:
            self.release = Release(
                release.id, release.tag, False, release.prerelease, release.target, True
            )

    store = Store()
    artifact = tmp_path / "pack.mrpack"
    archive(artifact, [("modrinth.index.json", b'{"files":[]}'), ("overrides/a", b"content")])
    store.tag = "a" * 40
    store.release = Release(1, "v0.1.0-test.1", True, True, "a" * 40)
    with pytest.raises(PackError, match="original"):
        publish_release(store, "0.1.0-test.1", "b" * 40, artifact, "notes")
    store.assets[artifact.name] = artifact.read_bytes()
    assert publish_release(store, "0.1.0-test.1", "a" * 40, artifact, "notes") == "published"
    assert store.uploads == ["pack.mrpack.sha256"]
    assert store.release is not None
    assert not store.release.draft
    assert store.release.prerelease
    archive(artifact, [("modrinth.index.json", b'{"files":[]}'), ("overrides/a", b"content")], 2024)
    assert publish_release(store, "0.1.0-test.1", "b" * 40, artifact, "notes") == "skipped"
    archive(artifact, [("modrinth.index.json", b'{"files":[]}'), ("overrides/a", b"changed")])
    with pytest.raises(PackError, match="increase"):
        publish_release(store, "0.1.0-test.1", "b" * 40, artifact, "notes")
    assert store.uploads == ["pack.mrpack.sha256"]

    not_immutable = Store()
    not_immutable.tag = "c" * 40
    not_immutable.release = Release(1, "v0.1.0", False, False, "c" * 40, False)
    with pytest.raises(PackError, match="not immutable"):
        publish_release(not_immutable, "0.1.0", "c" * 40, artifact, "notes")

    fresh = Store()
    archive(artifact, [("modrinth.index.json", b'{"files":[]}')])
    assert publish_release(fresh, "0.1.0", "c" * 40, artifact, "notes") == "published"
    assert fresh.tag == "c" * 40
    assert fresh.uploads == ["pack.mrpack", "pack.mrpack.sha256"]
    assert fresh.release is not None
    assert not fresh.release.prerelease

    from aeroscapes_pack.release_seed_map import PACKAGES

    desktop = Store()
    downloads = {name: name.encode() for name in PACKAGES}
    with pytest.raises(PackError, match="Incomplete"):
        publish_release(desktop, "1.6.1", "d" * 40, artifact, "notes", map_packages={"one": b"x"})
    assert desktop.release is None
    desktop.release = Release(2, "v1.6.1", True, False, "d" * 40)
    desktop.assets[PACKAGES[0]] = downloads[PACKAGES[0]]
    assert (
        publish_release(desktop, "1.6.1", "d" * 40, artifact, "notes", map_packages=downloads)
        == "published"
    )
    assert desktop.release.immutable
    for name in PACKAGES:
        assert desktop.assets[name] == downloads[name]
        assert desktop.assets[name + ".sha256"].endswith(f"  {name}\n".encode())
    del desktop.assets[PACKAGES[1]]
    with pytest.raises(PackError, match="seed-map"):
        publish_release(desktop, "1.6.1", "e" * 40, artifact, "notes", map_packages=downloads)


@pytest.mark.parametrize("historical", [False, True])
def test_release_notes_use_only_target_section_from_checked_snapshot(
    tmp_path: Path, monkeypatch: pytest.MonkeyPatch, historical: bool
) -> None:
    from aeroscapes_pack import release_cli
    from aeroscapes_pack.github_api import GitHub
    from aeroscapes_pack.github_release import Release
    from aeroscapes_pack.models import Project

    for locale in ("en", "ru"):
        filename = "CHANGELOG.md" if locale == "en" else "CHANGELOG.ru.md"
        changelog = tmp_path / f"docs/{locale}/changelog.md" if historical else tmp_path / filename
        changelog.parent.mkdir(parents=True, exist_ok=True)
        changelog.write_text(
            f"## 0.2.0\n\n- Current {locale}\n\n### 0.1.1\n\n- Previous {locale}\n"
        )
    github = GitHub("owner/repo", "test-token")
    monkeypatch.setattr(
        github,
        "releases",
        lambda: (
            Release(
                id=1,
                tag="v0.1.0",
                draft=False,
                prerelease=False,
                target="a" * 40,
                immutable=True,
            ),
        ),
    )
    monkeypatch.setattr(github, "tag_commit", lambda _tag: "a" * 40)
    monkeypatch.setattr(github, "generated_notes", lambda *_args: "PR references")
    monkeypatch.setattr(
        release_cli,
        "git",
        lambda _root, *args: "b" * 40 + "\tfeat: [0.2.0] atmosphere" if args[0] == "log" else "",
    )
    media = tmp_path / "tools/pack/release-media"
    media.mkdir(parents=True)
    image = f"https://raw.githubusercontent.com/alittlemore-craft/docs/{'a' * 40}/media/ice.png"
    pointer = f"{image}\nClimbing · Подъём\n"
    (media / "0.1.1.txt").write_text(pointer)
    body = release_cli.release_body(Project(tmp_path), github, "0.2.0", "b" * 40, tmp_path)
    assert body.startswith("## English\n")
    assert image not in body
    assert "- Current en" in body
    assert "- Current ru" in body
    assert "Previous" not in body
    assert "aeroscapes-ci-commit:" + "b" * 40 in body
    assert "https://github.com/owner/repo/commit/" + "b" * 40 in body
    assert "[Changelog](https://alittlemore-craft.github.io/docs/en/changelog/)" in body
    assert "[Documentation](https://alittlemore-craft.github.io/docs/)" in body

    (media / "0.2.0.txt").write_text(pointer + "giant-whale\n")
    illustrated = release_cli.release_body(Project(tmp_path), github, "0.2.0", "b" * 40, tmp_path)
    assert illustrated.endswith(body)
    site = "https://alittlemore-craft.github.io/docs/"
    assert illustrated.startswith(
        f"[![Climbing · Подъём]({image})]({site}en/changelog/#release-0.2.0)"
    )
    assert f"({site}ru/changelog/#release-0.2.0)" in illustrated
    for locale in ("en", "ru"):
        assert f"({site}{locale}/gallery/#giant-whale)" in illustrated


def test_release_image_without_video_and_invalid_pointers(tmp_path: Path) -> None:
    from aeroscapes_pack.release import release_media

    path = tmp_path / "tools/pack/release-media/0.2.0.txt"
    path.parent.mkdir(parents=True)
    commit = "a" * 40
    image = f"https://raw.githubusercontent.com/alittlemore-craft/docs/{commit}/cover.webp"
    path.write_text(f"{image}\nWhale · Кит\n")
    media = release_media(tmp_path, "0.2.0")
    assert image in media
    assert "gallery/" not in media

    for invalid in (
        image,
        image.replace(commit, "main") + "\nWhale",
        image.replace("https:", "http:") + "\nWhale",
        image.replace("docs/", "docs/../") + "\nWhale",
        f"{image}\nWhale](oops)",
        f"{image}\nWhale\nbad)anchor",
    ):
        path.write_text(invalid)
        with pytest.raises(PackError, match="0.2.0.txt"):
            release_media(tmp_path, "0.2.0")
