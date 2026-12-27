#!/usr/bin/env bash
set -euo pipefail
if [[ ${1:-} == setup ]]; then
  if [[ $RUNNER_OS == Linux ]]; then
    sudo apt-get update
    sudo apt-get install -y squashfs-tools libxkbcommon-dev libwayland-dev
  fi
  rustup toolchain install 1.100.1 --profile minimal --component rustfmt,clippy
  rustup override set 1.100.1
  exit
fi

cd "$(dirname "$0")/.."
host=$(rustc -vV | sed -n 's/^host: //p' | tr -d '\r')
mkdir -p dist
python=python3
if [[ $host == x86_64-pc-windows-msvc ]]; then
  python=python
fi
cargo metadata --locked --format-version 1 --filter-platform "$host" |
  "$python" packaging/licenses.py > dist/THIRD-PARTY.txt
case "$host" in
  x86_64-unknown-linux-gnu)
    if [[ -z ${APPIMAGE_RUNTIME:-} ]]; then
      export APPIMAGE_RUNTIME="$PWD/dist/runtime-x86_64"
      curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
        --retry 3 --max-time 120 -H 'Accept: application/octet-stream' \
        https://api.github.com/repos/AppImage/type2-runtime/releases/assets/657374641 \
        --output "$APPIMAGE_RUNTIME"
    fi
    bash packaging/appimage.sh
    ;;
  x86_64-pc-windows-msvc)
    cargo test --release --locked
    file=seed-map-windows-x86_64.zip
    "$python" -m zipfile -c "dist/$file" "${CARGO_TARGET_DIR:-target}/release/seed-map.exe" \
      NOTICE.md COPYING fonts/OFL.txt dist/THIRD-PARTY.txt
    "$python" -m zipfile -t "dist/$file"
    (cd dist && sha256sum "$file" > "$file.sha256")
    ;;
  aarch64-apple-darwin)
    cargo test --release --locked
    file=seed-map-macos-arm64.zip
    work=$(mktemp -d)
    trap 'rm -rf -- "$work"' EXIT
    app="$work/seed-map.app"
    mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources"
    cp NOTICE.md COPYING fonts/OFL.txt dist/THIRD-PARTY.txt "$app/Contents/Resources/"
    install -m755 "${CARGO_TARGET_DIR:-target}/release/seed-map" "$app/Contents/MacOS/seed-map"
    version=$(sed -n 's/^version = "\(.*\)"$/\1/p' Cargo.toml)
    cat > "$app/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<plist version="1.0"><dict>
  <key>CFBundleIdentifier</key><string>craft.alittlemore.seed-map</string>
  <key>CFBundleExecutable</key><string>seed-map</string>
  <key>CFBundleName</key><string>seed-map</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleVersion</key><string>$version</string>
  <key>CFBundleShortVersionString</key><string>$version</string>
  <key>NSHighResolutionCapable</key><true/>
</dict></plist>
PLIST
    plutil -lint "$app/Contents/Info.plist"
    codesign --force --sign - "$app"
    codesign --verify --strict "$app"
    ditto -c -k --keepParent "$app" "dist/$file"
    (cd dist && shasum -a 256 "$file" > "$file.sha256")
    ;;
  *) echo "Unsupported target: $host" >&2; exit 1 ;;
esac
