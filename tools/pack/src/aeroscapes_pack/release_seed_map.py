"""Validate the three native seed-map downloads without running CI payloads."""

import io
import zipfile
from pathlib import Path

from aeroscapes_pack.data import PackError
from aeroscapes_pack.release import version_key

APPIMAGE = "seed-map-x86_64.AppImage"
WINDOWS = "seed-map-windows-x86_64.zip"
MACOS = "seed-map-macos-arm64.zip"
PACKAGES = (APPIMAGE, WINDOWS, MACOS)


def check_map_target(root: Path, version: str) -> bool:
    if version_key(version) < version_key("1.6.1"):
        return False
    target = root / "tools/seed-map/src/lib.rs"
    if (
        not target.is_file()
        or f'pub const PACK_TARGET: &str = "{version}";' not in target.read_text().splitlines()
    ):
        raise PackError(f"seed-map must target pack {version}")
    return True


def check_map_package(name: str, content: bytes) -> None:
    if name == APPIMAGE:
        if content[:4] != b"\x7fELF" or content[8:11] != b"AI\x02" or content[18:20] != b"\x3e\0":
            raise PackError("Expected a type 2 x86_64 AppImage")
        return
    if name not in (WINDOWS, MACOS):
        raise PackError(f"Unknown seed-map download {name}")
    executable = "seed-map.exe" if name == WINDOWS else "seed-map.app/Contents/MacOS/seed-map"
    with zipfile.ZipFile(io.BytesIO(content)) as archive:
        names = archive.namelist()
        if names.count(executable) != 1:
            raise PackError(f"Expected one {executable} in {name}")
        with archive.open(executable) as binary:
            header = binary.read(4096)
        if name == WINDOWS:
            offset = int.from_bytes(header[60:64], "little")
            if header[:2] != b"MZ" or header[offset : offset + 6] != b"PE\0\0\x64\x86":
                raise PackError("Expected a Windows x64 executable")
        elif (
            header[:8] != b"\xcf\xfa\xed\xfe\x0c\x00\x00\x01"
            or not archive.getinfo(executable).external_attr >> 16 & 0o111
            or "seed-map.app/Contents/Info.plist" not in names
        ):
            raise PackError("Expected a macOS arm64 app bundle")
