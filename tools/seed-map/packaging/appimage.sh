#!/bin/sh
# Package an already built x86_64 Linux binary using a verified type 2 runtime.
set -eu
cd "$(dirname "$0")/.."
runtime=${APPIMAGE_RUNTIME:?Point APPIMAGE_RUNTIME to the pinned runtime-x86_64}
binary=${CARGO_TARGET_DIR:-target}/release/seed-map
test -x "$binary"
printf '%s  %s\n' '617aa77314d57c8b8e4fae9c3f0b35af7b30d5529cb69e98f64f92510ed98a46' "$runtime" | sha256sum -c -
dir=$(mktemp -d "${TMPDIR:-/tmp}/seed-map.XXXXXXXX")
trap 'rm -rf -- "$dir"' EXIT
app="$dir/AppDir"
mkdir -p "$app/usr/bin" "$app/usr/share/doc/seed-map" dist
install -m755 "$binary" "$app/usr/bin/seed-map"
ln -s usr/bin/seed-map "$app/AppRun"
cp NOTICE.md COPYING dist/THIRD-PARTY.txt fonts/OFL.txt packaging/AppImage-LICENSE "$app/usr/share/doc/seed-map/"
cat > "$app/seed-map.desktop" <<'DESKTOP'
[Desktop Entry]
Type=Application
Name=seed-map
Comment=Offline island map for Aeroscapes Reimagine
Exec=seed-map
Icon=applications-science
Categories=Utility;
Terminal=false
DESKTOP
mksquashfs "$app" "$dir/image" -noappend -no-progress -all-root -processors 2 -comp zstd
cat "$runtime" "$dir/image" > "$dir/seed-map.AppImage"
install -m755 "$dir/seed-map.AppImage" dist/seed-map-x86_64.AppImage
cd dist
sha256sum seed-map-x86_64.AppImage > seed-map-x86_64.AppImage.sha256
sha256sum --check seed-map-x86_64.AppImage.sha256
