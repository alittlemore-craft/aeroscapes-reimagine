"""Write the release checksum with two spaces and LF on every platform."""

import hashlib
import sys
from pathlib import Path


def main() -> None:
    package = Path(sys.argv[1])
    digest = hashlib.sha256(package.read_bytes()).hexdigest()
    checksum = package.with_name(package.name + ".sha256")
    checksum.write_bytes(f"{digest}  {package.name}\n".encode("ascii"))


if __name__ == "__main__":
    main()
