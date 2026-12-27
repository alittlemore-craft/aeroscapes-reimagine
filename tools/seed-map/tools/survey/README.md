# Overworld structure reference

This developer tool measures the effective structure sets and valid structure
starts in a disposable Aeroscapes Reimagine 1.6.0 server. The map runs offline
without this jar. Keep the survey out of the pack and player profiles.
The 1.6.1 preview uses the same generator as 1.6.0. Rebuild the profile
and repeat the comparisons when a pack changes its generator.

## Build

Use Bash and JDK 25 at the pack root. Run `make companion-check` once to
populate the local Gradle cache and the NeoForge development jar.

```sh
bash tools/seed-map/tools/survey/build.sh .runtime/start_survey.jar .runtime/fossils.bin
cmp .runtime/fossils.bin tools/seed-map/data/fossils-1.6.0.bin
```

The optional second output reads the footprint columns from the pinned Sky
Fauna 0.1.0.alpha.8 jar. Each column stores signed X, Y and Z bytes in
`FossilShape` order for the whale, sky ray and flyer. Only the first output
belongs in the disposable server's `mods/` folder.

## Run on a fresh world

Prepare a dedicated [test server](../../../../CONTRIBUTING.md) under
`.runtime/` with Minecraft 1.21.1, NeoForge 21.1.248, the server files from
the pack and an accepted EULA. Use a separate installation per seed. Set
`level-type=minecraft:normal`, `generate-structures=true` and `level-seed=42`
in `server.properties`. For the other reference worlds use seeds `1`,
`-20261122` and `17001601`. The survey runs on the server thread. For this disposable run,
set `max-tick-time=-1` and keep the external timeout.

```sh
server=.runtime/survey-42
cp .runtime/start_survey.jar "$server/mods/"
tools/pack/.venv/bin/aeroscapes-smoke --root . --directory "$server" \
  --timeout 600 --ready-marker 'Start survey finished'
cat "$server/seed-map-survey/survey-summary.txt"
```

The survey covers chunks from -64 through 63 on both axes. Set
`-Dsurvey.radius=N` in the server's `user_jvm_args.txt` with N from 1 through 256 for the interval
`[-N, N)`. To check additional chunks, prepare `survey-targets.tsv` in the
server directory before startup, with one tab-separated pair of chunk X and Z
per line, no header and no duplicates. For example, on seed 42 use
`printf '243\t-329\n' > "$server/survey-targets.tsv"` to check a fossil.

Use `-Dsurvey.jigsawTargets=3` to select three additional grid candidates
per Jigsaw set without Rust predictions. Targets lie outside the larger of
the survey square and the standard 128 by 128 chunk square. An explicit
`survey-targets.tsv` overrides this option. For a separate sample enriched
with successes, generate a target file from the current profile before
starting another fresh server.

```sh
cargo run --manifest-path tools/seed-map/Cargo.toml --release --locked --example targets -- 1 256 > "$server/survey-targets.tsv"
```

This example takes the seed and a maximum probe count per set. It includes
the first three passing grid positions per set and the first predicted
start when found. Treat targeted cases separately from the contiguous
survey when interpreting rates. Verify `extra-summary.txt` for these cases.

## Read the measurements

A successful run creates a fresh `seed-map-survey/` directory. Check
`mismatches=0` in `survey-summary.txt`. Registry and measurement tables have headers. The two Jigsaw files use tagged records.

* `sets.tsv` lists active Overworld sets in generator order. `sets_all.tsv`
  includes other sets that exclusions can reference. The JSON uses the
  registered codecs. Some mods add restrictions outside that JSON, so
  compare placement against the measured candidates.
* `structures.tsv`, `biomes.tsv` and the `*_tags.tsv` files resolve structure
  types, eligible biomes and registry tags. `rings.tsv` covers the entire
  concentric placement, including positions outside the survey.
* `jigsaw.tsv` walks the active Jigsaw-only sets and their reachable template
  pools, including fallbacks and aliases. The two previously modelled sets
  for ancient dungeons and whale falls retain their dedicated predictors.
  Template masks use a four-digit hexadecimal run length and a two-digit
  byte, with X varying fastest, then Z and Y. Bits 7, 6 and 5 represent
  original non-air, effective air and an occupied cell. The low five bits
  encode the discovery predicates below. Inspect `jigsaw-audit.tsv` for
  missing templates or pools, multiple palettes and mod-specific delegates.
* `discoveries.tsv` records the loaded biome lists, weighted template slots,
  joint offsets and support masks for `aeroscapes_reimagine:surface_discoveries`.
  Each group of eight hex digits in a shape stores local X/Y/Z and one flag byte.
  Bits 0 and 1 mean floor and passage. The upper bits encode door facing from
  north clockwise, starting at 1. A dash represents an empty mask.
  Check the effective Lithostitched `breaks_seed_parity` setting as well.
  With it enabled, the two desert rock pools rank unit-weight pieces by
  descending random float. Compare seed 42 chunks (-706, -3750), (1337, -3738),
  (-3568, -3729) and (2823, -3729) to exercise retries and empty sites.
* `candidates.tsv` records every passing `isStructureChunk` call.
  `rejected.tsv` covers random-spread grid hits rejected by frequency or
  interaction checks.
* `starts.tsv` contains valid starts returned by `ChunkGenerator.createStructures`
  on fresh protochunks. X and Z are chunk indices. Bounds and anchors are
  block coordinates. Island stops use their saved anchor and horizontal
  facing. Other structures use the first piece's locator and facing -1.
  `first_pieces.tsv` records that piece's type and bounds.
* `checks.tsv` compares a sample of empty and occupied chunks against the
  server's `STRUCTURE_STARTS` stage. For optional targets the `extra_*.tsv`
  files include every requested comparison and the actual server starts.
  Keep those targeted measurements separate from the complete square.

This checks the start before block placement. A valid start does not establish
which blocks survive later terrain changes or decoration.

## Regenerate and compare

From the pack root, replace `DUMP` with the measured `seed-map-survey` directory.
Use a temporary output first. Compare the generated files with the matching
files in `tools/seed-map/` before updating the checked-in profile.

```sh
uv run --locked --project tools/pack aeroscapes-pack seed-map structures --directory DUMP --target .runtime/map-profile
cmp DUMP/discoveries.tsv tools/seed-map/data/discoveries-1.6.0.tsv
cargo run --manifest-path tools/seed-map/Cargo.toml --locked --release --example compare -- DUMP
cargo run --manifest-path tools/seed-map/Cargo.toml --locked --release -- --survey DUMP
```

After reviewing the export, run these from the pack root.

```sh
make seed-map-profile SURVEY=DUMP
make -s seed-map-compare SURVEYS="DUMP SECOND_DUMP" > .runtime/jigsaw.tsv
```

The Jigsaw example compares start IDs, locator coordinates and piece counts.
It merges overlapping samples by seed, set and chunk and rejects conflicting
observations. It writes TSV on stdout and includes sets with no observations
in its stderr totals. Use `SET=namespace:id` or `TARGET_ONLY=1` for diagnosis.
The general `compare` example covers the full grid and all available start
models. Both accept multiple directories. For every set it compares
the candidate stream by set and chunk. It scores only the fully modelled
sets against actual starts, using structure ID, chunk and locator X/Y/Z.
Per-set counts distinguish exact starts from correct rejections. Extra
targeted chunks are scored separately when present. Any unexpected
candidate, missing start, extra start or coordinate difference fails the run.
A match on one or more seeds is sample evidence. It does not certify every
world or every structure in the registry.
