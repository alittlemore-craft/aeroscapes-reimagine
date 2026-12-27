# Project and data credits

The terrain profile comes from Aeroscapes Reimagine 1.6.0. It adapts the
island layout, density and basin calculations of Aeroscapes Reimagine 0.1.0
(GPL-3.0-or-later) to Rust. The corresponding license text is in COPYING.
The original mod uses world generation parameters from Aero Islands 1.1.1
by Isabel / nuclearobelisk (Modrinth tGVwBATM, bzJ2edxy, GPL-3.0-or-later).
This implementation changes the evaluation strategy and outputs sampled
heights and surface types instead of chunks. It has no game or mod runtime.

The experimental biome profile is derived from an initialized private
Aeroscapes Reimagine 1.6.0 server (Minecraft 1.21.1, NeoForge 21.1.248).
It uses the [Terralith 2.5.8](https://modrinth.com/mod/terralith/version/MuJMtPGQ)
offset parameters from Stardust Labs and effective climate ranges,
including Nature's Spirit and Spawn. Regional selection and replacements
target TerraBlender 4.1.0.8, Blueprint 8.1.1, Biolith 3.0.14 and the pack's
Wetland Whimsy rules. Biome IDs belong to the respective projects. The [Stardust Labs license](https://github.com/Stardust-Labs-MC/license/blob/main/license.txt)
covers the original mod. The index describes effective runtime climate
ranges. It contains no mod code, datapacks or textures.

The structure profile records IDs, biome membership and placement parameters
from the same initialized server. The start models adapt Aeroscapes Reimagine
and Sky Fauna 0.1.0.alpha.8 (GPL-3.0-or-later). The latter's compact lowest-bone
footprints can be regenerated with tools/survey/Footprints.java. The predictor
also uses dimension and placement data for Philip's Ruins 2.0, Hybrid Aquatic
1.7.4, Supplementaries and Create Aeronautics structures. The discovery
masks and pool metadata come from the loaded Moog's Voyager Structures
5.1.3, Formations Overworld 1.0.5c, imst 2.2.1c and Feur desert and jungle
extensions for 1.21.1. Child selection accounts for Lithostitched 1.8.1
and Structure Layout Optimizer 1.0.12. The Jigsaw profile includes pool
weights, joint metadata, dimensions and run-length encoded placement
predicates from the initialized pack. These masks do not store block IDs
or block entity data.
No structure templates, textures or game binaries are included. This tool is
independent of Mojang, Microsoft and the referenced projects. The release packages
include third-party library and font notices in THIRD-PARTY.txt.

Open Sans Regular and SemiBold are included under the SIL Open Font License
in fonts/OFL.txt. The Linux bundle uses the upstream AppImage type 2 runtime
at fedfad51acc2860b2916a1eef32ba4a500ff31ef. Its notice and library references
are in packaging/AppImage-LICENSE. The Rust dependencies are locked in Cargo.lock.
Source for each release is available under `tools/seed-map` in the
[corresponding pack tag](https://github.com/alittlemore-craft/aeroscapes-reimagine/tags).
See the [egui license](https://github.com/emilk/egui/tree/0.32.3) for the UI libraries.
