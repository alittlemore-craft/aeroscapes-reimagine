"""Collect crate and bundled font notices from cargo metadata for this target."""

import json
import sys
from pathlib import Path


def notices(root: Path, package: str) -> list[Path]:
    files = [
        path
        for path in root.iterdir()
        if path.is_file()
        and path.name.upper().startswith(("LICENSE", "LICENCE", "NOTICE", "COPYING"))
    ]
    if package == "epaint_default_fonts":
        files.extend((root / "fonts").glob("*.txt"))
    return sorted(files)


def main() -> None:
    metadata = json.load(sys.stdin)
    sys.stdout.reconfigure(encoding="utf-8")
    texts: dict[str, list[str]] = {}
    for package in metadata["packages"]:
        if package["source"] is None:
            continue
        name = package["name"]
        label = f"{name} {package['version']}"
        print(
            label,
            package["license"] or package["license_file"],
            package["repository"] or "",
        )
        for path in notices(Path(package["manifest_path"]).parent, name):
            text = path.read_text(encoding="utf-8").strip()
            if text:
                texts.setdefault(text, []).append(f"{label} ({path.name})")
    for text, labels in texts.items():
        print("\n", ", ".join(labels), "\n", text, sep="\n")


if __name__ == "__main__":
    main()
