# seed-map

An offline Rust desktop map for the Aeroscapes Reimagine Overworld island
preset. The experimental **0.1.0** release targets pack **1.6.1**. Its
generator is unchanged from **1.6.0**, the profile measurement version.
See the [illustrated guide](https://alittlemore-craft.github.io/docs/en/experience/world/seed-map/)
for downloads, platform instructions and prediction limits.

The interface is in Russian. All calculations run locally without a game
installation, Java runtime, save or network connection.

## Try the map

1. Open seed **42** with **Открыть** or Enter. The initial selection at
   **X -272, Z -296** has two surfaces, **Y 212** and **Y -3**. This
   is a fixed example location, independent of player spawn. Numbers are
   parsed as signed Java longs. Other nonempty seeds use Java's UTF-16
   string hash. The bottom bar identifies the seed currently on the map.
2. Pick **Y -3** to keep the lower surface in a 64-block window.
   **Все** restores the full height range. **Диапазон** allows editing
   either end. Toggle rock, water, lava and overlapping surfaces independently.
   **Ярусы** colors the map by the number of visible surfaces per column.
3. Drag to pan. Use the wheel or + and − to zoom. Click the map or enter
   integer X and Z and press **Найти**. The section follows the selected Z.
   Click the section to change X. **К началу** restores the initial view.
   Scroll the sidebar for additional filters and **Сбросить фильтры**.
4. Enable **Биомы** and adjust **Срез Y** one block at a time. Hover over
   the map for the registry ID at the pointer. Click to retain the point in
   the sidebar. Hatching colors can repeat. Use the ID to identify a biome.
5. Enable **Структуры**. **Прогноз** filters out rejected candidates for
   the sets with a Rust start model. On seed 42 click the diamond near
   **X -357, Z -364** to inspect a survey camp at **Y 120**. The surface
   above it is at Y 121. **Сетка** shows potential chunks for all 125 sets.
   Search set names or IDs, hover for details and use **Только** to isolate
   one set. Bulk toggles affect just the sets matching the current search.
   Terrain and height filters do not hide structures.
6. In **Прогноз**, search for `surface_discoveries` and press **Только**
   beside **Малые постройки**. On seed 42 inspect the well at **X -111,
   Y -3, Z 240**. The filter selects the whole set of 32 possible structures.
   The marker identifies the member that passed the placement checks.

## What the map predicts

- The base generator returns the first air Y above each solid or liquid
  span. It models island density and custom basins. Surface decorations,
  structures, carvers and other aquifers can change the world in play.
  The visible sampling step is in the bottom bar. Zoom in for fine features.
  Selected coordinates are evaluated independently of the overview grid.
  The section shows surface levels only. It cannot certify flight clearance.
- Biome hatching uses the selected block Y, independent of surface filters.
  The overview samples every second terrain cell at steps of 4 or larger.
  Zoom to a step of one block for a full-resolution slice. The sidebar and
  pointer always query the exact block coordinates. A biome may extend into
  open air. An empty point in the sidebar is labeled **Пустота**.
- The predictor uses the pack's climate router, regional trees, island
  overrides, placement rules and block-level biome selection. For equal
  distances it replays the enclosing section in Y/Z/X order. The game's
  previous query on the same worker can change ties, so an independently
  generated world may differ. The map does not read an existing save.
- Zoom keeps already sampled terrain and the current Y slice visible while
  refining them. The progress bar includes background work. Changing the
  seed invalidates those samples.
- The grid layer models weighted structure sets, their own spread, frequency,
  exclusion rules, stronghold rings and the Spawn Dodo Island search. A grid
  hit is the center of a chunk. A valid structure still needs an eligible
  biome, an assembly and a suitable site. Distant ring and Dodo searches can
  take several seconds the first time. The worker caches results by seed
  and discards stale requests when the view changes.
- Rust predicts starts for 96 of the 125 Overworld sets. A shared Jigsaw
  implementation handles 82 sets (179 structures) from the loaded registry.
  It selects and rotates the root, resolves pool aliases, connects child
  pieces, tests the completed assembly and applies the pack's terrain rules.
  The other 14 models cover stops, landing decks, rescue camps, airborne
  expeditions, tethered ships, Create Aeronautics vessels, Sky Fauna fossils,
  ancient dungeons from Philip's Ruins, mineshafts, buried treasure, whale
  falls and small surface discoveries. The remaining 29 sets are available
  in the grid layer or an imported survey. These predictions are experimental.
- Background workers search the center of the view first. Panning and zoom
  retain visible results. The in-memory cache keeps up to 65,536 accepted
  and rejected candidates on the current seed. The Jigsaw profile is
  embedded in the binary and its geometry loads on demand.
- Marker positions are the saved anchor of island stops or the first
  structure piece's locator. They are not the nearest entrance. Decoration
  can move or remove blocks. In particular, the buried treasure start at
  Y 90 cannot predict the final chest height, so the UI omits it. Whale
  falls in the test archive have a two-block start box, which does not
  establish that a visible skeleton exists.
- A [developer survey](tools/survey/README.md) can supply Java reference
  starts in a measured square. Pass `--survey DIRECTORY` at launch to open
  that seed, using **Java** for all recorded sets. A border marks the extent
  of the sampled starting chunks. A piece can extend beyond it. Switching
  seeds disables the reference layer. The app never runs the survey server.

## Build and check

From the pack root, run `make seed-map` and `make seed-map-check`. The commands
below run from `tools/seed-map/`. Use Rust with edition 2024 support and the native dependencies for eframe
with OpenGL. Linux builds enable both Wayland and X11. CI builds native packages for Windows x64,
macOS on Apple silicon and x86_64 Linux. Run `make seed-map-package` on
the target system to prepare the matching release files.

```sh
cargo run --release --locked
cargo fmt --check
cargo test --release --locked
cargo clippy --release --locked --all-targets -- -D warnings
```

For a Linux x86_64 AppImage, install squashfs-tools with zstd support.
Fetch the pinned upstream runtime once. The packaging script checks its
SHA-256 before use.

```sh
cargo build --release --locked
mkdir -p dist
curl --fail --location -H 'Accept: application/octet-stream' \
  https://api.github.com/repos/AppImage/type2-runtime/releases/assets/657374641 \
  -o dist/runtime-x86_64
APPIMAGE_RUNTIME="$PWD/dist/runtime-x86_64" ./packaging/appimage.sh
./dist/seed-map-x86_64.AppImage --appimage-extract-and-run
```

The last command runs without FUSE. The development bundle uses the host
system's graphics stack and C library. See [NOTICE.md](NOTICE.md) for
credits, provenance and licensing.


## Overworld profile

The runtime includes a compact index of the effective Overworld climate
ranges for 1.6.0. Its seven ordered trees represent the default region, five
Nature's Spirit regions and the Spawn slice. The index contains no coordinates
or expected results. The first byte of each node encodes either its child
count or a biome index plus seven. Leaf parameters are palette indices for
six inclusive intervals and one offset. See `src/terrain/tree.rs`.

To rebuild this file from an initialized server's climate dump, run
`uv run --locked --project tools/pack aeroscapes-pack seed-map biomes --directory DUMP --target tools/seed-map`
at the pack root. The
input pairs `trees.tsv` and `topology.txt` use depth-first order, one topology
line per region, one TSV row per leaf. Use the same filenames prefixed with
`slices-` for the overlay. Check the climate fields, regional weights, injected
rules and section palettes before reusing any of this with a different pack.
Tests include three entire saved chunk fingerprints and block-level examples.
