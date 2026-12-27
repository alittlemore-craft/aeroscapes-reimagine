# Aeroscapes pack tools

Private Python 3.14 package for building and validating the Aeroscapes Reimagine
modpack. It provides `aeroscapes-pack` and the bounded technical-server checker
`aeroscapes-smoke`; it is not installed into Minecraft.

From the repository root, use `make sync verify`. For direct CLI calls from that
root, use `uv run --locked --project tools/pack aeroscapes-pack check`.

This directory owns its `pyproject.toml`, `uv.lock`, `.python-version`, `src/`
and `tests/`. The CLI discovers the modpack repository by walking up from the
working directory; outside the checkout, pass `--root /path/to/repository`.

Development commands and verification scope are documented in
[development guide](../../CONTRIBUTING.md).

Each dependency metafile declares one source identity. The artifact audit checks
its download hashes, installation side and exported file.

- `[update.modrinth]` uses the project ID and version ID.
- `[update.curseforge]` uses positive integers `project-id` and `file-id`.
  The metadata identity is `curseforge:<project-id>` with the file ID as its version.
- `[source.maven]` pins the official download by `group`, `artifact` and `version`.
  The metadata identity is `maven:<group>:<artifact>`.
- `[source.github]` pins a GitHub release by `repository` (`owner/repo`) and `tag`.
  The metadata identity is `github:<owner>/<repo>` with the tag as its version.
  The download URL must match that release and the named file.

Maven and GitHub source pins have no automatic updater.

GitHub releases from 0.13.0 reference original publisher downloads in the local
`.mrpack` import. The manifest option `aeroscapes-restrict-export-domains` selects
this packwiz export mode. The verifier checks the exact URLs, sides, sizes and
SHA-512/SHA-1 values. The Modrinth publishing command rejects archives using this
mode. Historical source without the option retains the original restricted-host
and bundled-file checks. See the [third-party integration reference](../../metadata/README.md).

`build` fetches the pinned artifacts and audits native JARs before exporting.
The audit checks required dependency presence and required NeoForge ranges,
including nested JarJar modules on each installation side. Numeric and `-beta`
Maven interval bounds, exact ranges and unions follow the pinned loader's rules;
unsupported endpoint syntax fails explicitly. For Minecraft 1.21.1 with NeoForge
21.1.230, the audit retains FML 4.0.42's NeoForge 21.0.166 compatibility fallback.
Minecraft, Java, FML loader and other mods' version ranges, optional/incompatible
dependency rules and native JarJar selection remain launch checks. A successful
audit does not establish a successful Minecraft client start.

## Automated releases

CI verifies source, Java, Python and workflow definitions, then
builds and verifies a `.mrpack`. Branch pushes and pull requests run these checks;
PRs receive no publication credentials. Only successful **main push** exports are
retained as immutable Actions artifacts. Tags do not trigger duplicate pack CI.

The build runs `make release-check` before retaining an artifact. It reads the
original Actions event through `GITHUB_EVENT_PATH`, checks new pack versions
against the final PR title or main-push commit subject, and validates both target
changelog sections. It uses only `contents: read`; no release token is exposed to
PR code. Editing a PR title reruns CI. An export identical to an already published
version permits documentation/infrastructure updates without a new number or
numbered title. The gate fails closed on unavailable release metadata.
Read-only callers may not see drafts; pending-version reservations and interrupted
publication recovery remain the responsibility of the queue and publisher.

A separate publication workflow wakes after main CI, every 30 minutes, or through
`workflow_dispatch`. It follows actual push `before..head` receipts in CI run
names; intermediate commits inside one push are not separate releases. A
repository variable, `RELEASE_QUEUE_STATE`, records progress and any publication
started from a successful CI attempt. The coordinator exits while waiting for CI,
so waiting successors cannot occupy all runners. One workflow lock covers GitHub
publication and channel reconciliation. Wakeups may coalesce
because each run discovers the pending work again.

Release notes come from the current version's EN/RU sections in that exact head
snapshot. A failed integration-title check never supplies a publication artifact.
A corrective push can keep the same target and accumulated notes: the queue skips
the failed predecessor and processes the successful correction. Preserve the
number in the final merge/squash title as well as the PR title.

For a release with a visible change, add an optional
[`release-media/<version>.txt`](release-media/1.6.0.txt) to the same commit.
Use the exact pack version without `v`. Put each field on its own line.

1. An HTTPS `raw.githubusercontent.com/alittlemore-craft/` image URL pinned
   to a published 40-character commit SHA (PNG, JPEG or WebP).
2. Plain English and Russian alt text on one line.
3. Optionally, a shared gallery video anchor without the leading `#`.

Check both language versions of `changelog/#release-<version>` and any video
links before publishing. CI validates the file locally. GitHub shows the
linked image above both lists of changes. Modrinth reuses the GitHub notes.
Omit the file for text-only notes. The 1.6.0 example leaves the published
release unchanged.

### Full client ZIP

[`metadata/release-client-zip.toml`](../../metadata/release-client-zip.toml)
selects release versions that include a complete client ZIP alongside the
`.mrpack`. The `versions` list includes 1.0.0.

`make build-release-client-zip` runs on the checked main push. For a selected
version, the publisher retrieves both artifacts from the same successful run attempt,
checks the full ZIP against the archived commit and verifies the ZIP and SHA-256
on the draft before making the release immutable. See the [installation guide](https://alittlemore-craft.github.io/docs/en/install/#install-from-the-full-zip)
for the player procedure.

### One-time setup

All switches default to off. Follow the project's
[pack versioning](../../CONTRIBUTING.md#pack-versioning): set the next intended
version in `pack/pack.toml` and accumulate its changes in both changelogs until
integration. Local exports retain that target. The same procedure defines the
changelog hierarchy and when to select the next patch or milestone. Published
versions cannot be overwritten.
The workflow does not set secrets, repository variables, permissions or project
settings for you.

1. Install these workflows with all destinations disabled and wait for CI at the
   current main head to complete. Set `RELEASE_BASELINE_SHA` to that exact commit.
   It is the boundary before automatic publication, not a request to release that
   commit. Do not change it or manually edit/delete the queue state after starting.
2. Create repository secret `RELEASE_TOKEN` with a repository-scoped fine-grained
   GitHub token: **Contents write, Workflows write, Variables write, Actions read,
   Administration read**. Use a token whose resource owner is the organization
   that owns the pack repository. Keep it out of files and logs. Publication
   steps receive it; historical source snapshots are parsed, never executed with it.
3. Enable GitHub immutable releases. Allow the token to create `v<version>` tags
   under repository tag rules. Set `RELEASE_ENABLED=true` to enable GitHub releases.
4. Modrinth is optional and disabled when `MODRINTH_ENABLED` is unset or `false`;
   its project/token variables can remain unconfigured. To enable it later for
   an existing Modrinth **modpack** project, set `MODRINTH_PROJECT_ID`, secret
   `MODRINTH_TOKEN` with version-creation access, and `MODRINTH_ENABLED=true`.
   GitHub publication must also be enabled: Modrinth receives the exact published
   GitHub file, verified again against its original source and checksum.
   Set the required content disclosures in Modrinth's UI and then
   `MODRINTH_DISCLOSURES_CONFIRMED=true`; the stable API cannot verify them.
   Page synchronization is separately opt-in with `MODRINTH_PROFILE_ENABLED=true`
   and needs project-write access. Review the
   [profile sources, artwork provenance and enablement instructions](publishing/modrinth/README.md)
   before enabling it. A local `make modrinth-profile-check` validates the text and
   selected icon without network access; it also runs in `make verify`.
5. Leave `CURSEFORGE_ENABLED` unset or `false`. Its separate workflow and exporter
   are retained, but its outstanding requirements below prevent publication.
6. Push the intended release version to main after initializing the baseline.
   The baseline commit itself is not published, including after a manual dispatch.
   If it already contains the intended first version, a subsequent checked push
   can publish that still-unpublished version without another version bump.
   Changing repository variables alone does not start CI; scheduled reconciliation
   or a manual dispatch can discover later completed pushes. Settings changes are
   not a substitute for a successful source CI run.

Release versions must be strictly newer than previous published versions.
Reusing a published version with different pack contents fails. ZIP timestamps
and manifest formatting do not constitute a content change. Successful published assets are never replaced;
partially uploaded drafts resume from the same successful CI attempt and exact
retained artifact, including after a later failed CI rerun. Empty failed GitHub
upload placeholders may be removed only inside a draft.

### Recovery and limits

Scheduled runs reconcile a failed or missed publication wakeup. GitHub publication
and each channel report their own result. A Modrinth or CurseForge failure does
not prevent the other channels from running. Project moderation is a
separate state from successful upload; no workflow can automatically approve it.
The [documentation site](https://alittlemore-craft.github.io/docs/) is deployed
independently by ALittleMore Craft Docs.

A successful CI attempt is saved before the first GitHub release write. Its
original artifact is reused after ambiguous release/checkpoint responses; source
from another commit cannot silently replace it. A failed current CI push remains
pending for a rerun. Once a newer push supersedes a failed validation that never
started publication, that failed push is consumed without a release. Rerunning
that superseded push later does not retroactively publish it.

Modrinth uploads use a persistent per-project/version receipt. An interrupted
request is reconciled against the recorded version ID or exact listed metadata
before another upload is considered. If a request has an ambiguous outcome and no
matching version is visible, the workflow fails safely and scheduled runs keep
checking; it never blindly creates a duplicate. A request that never reached the
service may therefore need owner inspection before its intent can be reset. Keep
the receipt and service evidence; do not delete state to force a retry.

Force pushes, skipped/deleted CI push receipts, expired artifacts and changed
baseline/state fail visibly rather than guessing a release. Artifacts are kept
for 90 days (repository retention policy may impose a lower limit); GitHub's
rerun limits still apply. GitHub may delay/drop scheduled events or disable
inactive schedules, so this is not a guarantee against service outages. Protect
main from history rewrites and avoid `[skip ci]` on publication pushes. First
acceptance requires a real GitHub Actions prerelease and
Modrinth upload/retry with the configured credentials. Local API tests do not
establish that acceptance.

### Optional CurseForge channel

`make curseforge-check` validates the source and reviewed channel mapping and
reports readiness without publishing. The exporter can create a deterministic
client ZIP once all dependencies have a permitted path:

```sh
uv run --locked --project tools/pack python -m aeroscapes_pack.curseforge_pack --output /absolute/path/pack.zip
```

[`metadata/curseforge.json`](../../metadata/curseforge.json) records reviewed
file bindings and blockers. A complete mapping must cover every selected
dependency and match its primary SHA-512. Hosted files retain their verified
hashes; reviewed platform variants keep separate hashes and explanations.
These records do not change the Modrinth pack.

The disabled channel still has missing mappings and blocked files. The check
reports the current boundary; same-name substitutions or omitted dependencies
cannot establish readiness. Obtain exact hosted alternatives or confirmed
CurseForge non-hosted approval and redistribution rights. The loader ID must
match the pinned source platform. Live CurseForge import/validation remains
unverified.

`release-curseforge` checks published immutable GitHub assets against their exact
source and prepares the channel archive. It deliberately has **no upload POST**:
the documented Upload API provides neither an idempotency key nor a documented
owner listing of private pending uploads. Before enabling the channel, implement
and verify a durable upload journal with an explicit initialization/recovery
contract or an authoritative pending-file reconciliation capability. A public
file list alone cannot prove an ambiguous upload did not succeed. This disabled
preflight is not a completed unattended CurseForge publisher. It consumes no
CurseForge token. Its checks run independently of GitHub and Modrinth publication. Its optional workflow
requires `CURSEFORGE_PROJECT_ID` only when explicitly enabled.

### Local client ZIPs

Use the current checkout's pinned files to build a complete client game directory
or an importable CurseForge profile for local use.

```sh
uv run --locked --project tools/pack aeroscapes-pack local-client-zip \
  --output .runtime/aeroscapes-game-directory-local.zip
uv run --locked --project tools/pack aeroscapes-pack local-client-zip \
  --format curseforge --output .runtime/aeroscapes-curseforge-local.zip
```

For a game-directory ZIP, extract it into a new folder. In the Minecraft launcher,
select that folder as the game directory of a separate installation with the pack's
exact Minecraft and NeoForge versions, and select Java 25. For the CurseForge ZIP,
use **Import → Import Profile .zip** and select Java 25 for the resulting profile.
CurseForge may ask whether to include the ZIP's embedded files. They are required
to install the complete local profile.

For repeated import checks, keep a configured disposable CurseForge modding
folder and import into a fresh profile. In guest setup, select the Mojang
launcher option to reach the import menu without linking a Microsoft account.

Both formats include verified client dependencies and pack overrides. Minecraft,
NeoForge, Java, accounts and saves are supplied separately. Confirm redistribution
rights for embedded files before sharing an archive publicly. Use the separate
reviewed channel export for CurseForge project submission.

## Client integration tests

The client test mod runs the actual Minecraft client. It selects live widgets
by translation key, uses the game's interaction handlers, and checks the
screen and server responses at each step. Build the separate diagnostic JAR
from the repository root with the JDKs in [CONTRIBUTING.md](../../CONTRIBUTING.md).

```sh
GRADLE_USER_HOME="$PWD/.cache/gradle" mods/aeroscapes-reimagine/gradlew \
  -p mods/aeroscapes-reimagine clientRegressionJar
```

Keep a prepared client template under `.runtime/`. It needs the resolved pack
mods and overrides, local Minecraft and NeoForge assets and libraries, and
`launcher.args` with one JSON-quoted JVM or game argument per line. Use the
offline name `AeroscapesProbe`, access token `0`, and the template directory for
`--gameDir`. Keep its test worlds in `saves/` and map fixture names to their
folder names with `<fixture>.world` entries in `fixtures.properties`. Scenario
classes own the remaining properties and their expectations. Use a bootstrapped
character with survival inventory and command permission in each save. Keep a
pristine template for repeat runs. In a fresh template, set
`onboardAccessibility:false` in `options.txt` so the client reaches the title
screen, where the scripted checks start. When WorldWeaver is installed, also
set `internal.did_present_welcome_screen` to `true` in
`config/wover/client.json` in the disposable template.

Use a disposable copy of the NeoForge launcher libraries for tests if Modrinth
App can be installing or repairing the same loader. It can replace the remapped
Minecraft client JAR during bootstrap. With shared libraries, start the test
after the launcher finishes the installation or repair.

```sh
uv run --locked --project tools/pack aeroscapes-client-test \
  --template .runtime/client-fixture --instance .runtime/client-015-run \
  --archive dist/aeroscapes-reimagine-0.15.0.mrpack --suite 0.15.0 --timeout 1800
```

Use `--case` to repeat named cases and `--suite all` for a major milestone.
Linux runs require Xvfb, `xvfb-run`, `xauth` and GNU `timeout`. Pass
`--xvfb-run /absolute/path/to/xvfb-run` for a local installation with Xvfb in
the same directory. The client renders on a separate X server with software
OpenGL and OpenAL Soft's null output. It has its own input, window and audio
output, independent of the desktop and Minecraft sound settings. The launcher
gives the process group a hard deadline and shuts it down on interruption.
For a background run with an independent stop command, prefix the launcher
command with `systemd-run --user --collect --unit=aeroscapes-client-integration
--property=RuntimeMaxSec=1900 --property=TimeoutStopSec=15`. Stop that run with
`systemctl --user stop aeroscapes-client-integration`.
The runner checks installed mod bytes before launching, copies the diagnostic
JAR into the test instance, and exits nonzero on an incomplete or failed run.
`client-report.json` records startup, scenario and step durations, and
`suite-report.json` summarizes all completed phases and repeated error
messages by thread and logger. It retains the full log next to the report,
including early loader output. Review error counts against the same pack
and fixture; they are diagnostic and do not decide scenario results. Failures
include the failed step and a screenshot in the test instance. For comparable
timings, use the same saves, launcher cache, renderer and hardware. Set
`--language ru_ru` or `--language en_us` when reproducing a locale-specific UI
issue. Software rendering is suitable for UI and resource loading checks.
Measure GPU performance and driver-specific behavior on the affected graphics
stack.

Use `--suite 1.4.1 --case branded-startup` with the interface resource pack
selected to check the loading screen and title menu without opening a world.
The case saves the loading and menu frames in the disposable instance and
checks that the interface pack remains selected and that the Singleplayer
button works. On Linux, use the same case with
`--xvfb-run "$PWD/tools/pack/tests/fixtures/wayland-awt/xvfb-wayland"`
and `startup.expectHeadlessAwt=true` in the disposable template's
`fixtures.properties` to test Wayland-specific AWT behavior with an isolated
Minecraft window.

The 0.18.0 suite checks Sable plot lighting during native ship assembly and
boarding with ScalableLux installed. Map `sable-lighting.world` to a disposable
overworld save with the fixture chunks at x=0..2 and z=-1..1 available. The
case clears its test area above y=82 and builds the stock test airship there.

The 0.15.0 suite uses one client for four independent journeys: accepting and
resolving a rescue, completing an MCA resident errand, adding a waypoint to
Xaero through the keeper's dialogue, and handling freight through the board,
compass and journal. Each journey opens its own save and uses real controls for the
actions under test. The milestone suite adds keeper trading and, after a
successful waypoint case, two replays for restart persistence and isolation
from a clean client directory. Named cases can be selected directly with the
appropriate fixture. The waypoint fixture uses a walkable deck in a real
village. Natural flight and foot approaches need independent world checks.

Keep a client journey when it covers complex behavior a server check cannot
establish, such as a dialogue action opening and updating a waypoint on the
client map. Add a focused regression case when reproducing the failure requires
a running client, such as a crash before the title screen or after world entry.
Exercise the actions and check the resulting state at each meaningful
transition. Use one-time checks for routine visual or layout fixes, static
checks for translation text and data, and dedicated servers for mechanics such
as physics, raids, payouts and persistence. Owner acceptance covers appearance,
controls and feel.

## Repeatable ship progression smoke check

Run from the repository root with the build JDKs configured as described in the
[development guide](../../CONTRIBUTING.md). Supply the Java 25
executable and a file containing the owner's accepted Minecraft EULA:

```sh
make smoke-ship JAVA_BINARY=/absolute/path/to/java25/bin/java EULA_FILE=/absolute/path/to/eula.txt
```

The target builds the separate diagnostic JAR, installs the current pack in a
new disposable server under `.runtime/`, uses seed 1 and waits for the explicit
completion marker before saving and stopping. It never opens a client or
changes an existing world. The printed directory retains the smoke result and
log. The setup requires the same network and loopback access as the existing
technical-server installer; the owner must accept the EULA before supplying
the file.

The fixture checks loaded crafting and smelting recipes, their outputs and
crafting remainders, selected Create processing recipe data, tool harvest
permissions and loot tables, and selected resources, a log and a water source
in a finite natural sample near the seed-1 spawn. Ingredients supplied to recipe
tests are not tracked through a player's complete inventory. A missing resource
fails this sample but is not a universal generation failure or proof of an
unreachable survival path.

The server also runs a water-powered Create press, captures a Blaze and heats a
basin for brass, and uses a saw and press to make an engine assembly through
the actual sequenced recipe. Unpowered and unheated controls check the press
and mixer boundaries. The mixer and engine stages use diagnostic creative
motors; the water wheel is checked separately. The fixture supplies some
ingredients and does not prove travel to their sources. It also uses the
server-side glue selection and physics assembler to create a physical object
with a portable engine. It checks coal consumption and shaft rotation before
assembly, preserved engine burn time, glued blocks and an unglued control.
Complete resource acquisition, client controls, flight and the owner's
save/reload checks remain separate work. A passing marker is not owner
acceptance of the survival route.

### Desktop downloads

Starting with pack 1.6.1, Verify pack also builds seed-map on three native
runners. Each main push retains the Windows x64 ZIP, macOS arm64 app ZIP
and Linux x86_64 AppImage as separate artifacts. Each artifact contains
the package and its SHA-256 file. Its name includes the run ID and attempt.
If a job fails, rerun the entire workflow so all downloads belong to one
successful attempt.

The release queue checks the pack target, expected executables, architecture
and hashes before opening the GitHub draft. The draft must contain the full
set before publication. A retry can fill in missing files. It never replaces
an existing download. The application runs separately from the game.
