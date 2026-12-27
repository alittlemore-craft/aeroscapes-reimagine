"""A missing desktop package must stop the release before any GitHub write."""

import io
import sys
import zipfile
from pathlib import Path

import pytest

from aeroscapes_pack.data import PackError
from aeroscapes_pack.github_api import GitHub
from aeroscapes_pack.github_release import checksum
from aeroscapes_pack.release_cli import checked_map_packages
from aeroscapes_pack.release_seed_map import APPIMAGE, MACOS, PACKAGES, WINDOWS, check_map_target
from aeroscapes_pack.runtime import run_command


@pytest.mark.parametrize("name", PACKAGES)
def test_native_checksum_matches_release_format(tmp_path: Path, name: str) -> None:
    script = Path(__file__).resolve().parents[2] / "seed-map/packaging/checksum.py"
    package = tmp_path / name
    payload = b"\x00\r\n\xff\n"
    package.write_bytes(payload)
    run_command([sys.executable, str(script), str(package)])
    assert (tmp_path / (name + ".sha256")).read_bytes() == checksum(name, payload)


def test_map_target(tmp_path: Path) -> None:
    target = tmp_path / "tools/seed-map/src/lib.rs"
    target.parent.mkdir(parents=True)
    target.write_text('pub const PACK_TARGET: &str = "1.6.1";\n')
    check_map_target(tmp_path, "1.6.1")
    with pytest.raises(PackError, match="target"):
        check_map_target(tmp_path, "1.6.2")


def native_zip(name: str) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w") as archive:
        if name == WINDOWS:
            archive.writestr("seed-map.exe", b"MZ" + bytes(58) + b"@\0\0\0PE\0\0\x64\x86")
        else:
            executable = zipfile.ZipInfo("seed-map.app/Contents/MacOS/seed-map")
            executable.external_attr = 0o755 << 16
            archive.writestr(executable, b"\xcf\xfa\xed\xfe\x0c\0\0\x01")
            archive.writestr("seed-map.app/Contents/Info.plist", b"<plist/>")
    return buffer.getvalue()


@pytest.mark.parametrize("defect", ["ok", "wrong_attempt", "hash", "wrong_platform"])
def test_desktop_artifacts(monkeypatch: pytest.MonkeyPatch, defect: str) -> None:
    github = GitHub("owner/repo", "test")
    packages = {
        APPIMAGE: b"\x7fELF" + bytes(4) + b"AI\x02" + bytes(7) + b">\0",
        MACOS: native_zip(MACOS),
        WINDOWS: native_zip(WINDOWS),
    }
    records = []
    downloads = {}
    for index, name in enumerate(PACKAGES):
        attempt = 1 if name == MACOS and defect == "wrong_attempt" else 2
        records.append({"name": f"{name}-42-{attempt}", "id": index, "expired": False})
        content = packages[WINDOWS if name == MACOS and defect == "wrong_platform" else name]
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w") as archive:
            archive.writestr(name, content)
            archive.writestr(
                name + ".sha256",
                b"wrong" if name == WINDOWS and defect == "hash" else checksum(name, content),
            )
        downloads[f"/actions/artifacts/{index}/zip"] = buffer.getvalue()
    monkeypatch.setattr(github, "json", lambda *_args: {"artifacts": records})
    monkeypatch.setattr(github, "request", lambda _method, path: downloads[path])
    if defect == "ok":
        assert checked_map_packages(github, 42, 2) == packages
    else:
        with pytest.raises(PackError):
            checked_map_packages(github, 42, 2)
