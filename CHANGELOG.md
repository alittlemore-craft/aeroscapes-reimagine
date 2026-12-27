---
title: Changelog
description: Version history.
status: available
---

## 1.7.0

### 1.6.1

- The experimental `seed-map` 0.1.0 desktop app shows Overworld islands, heights and biomes from a seed. It predicts starts for 96 of 125 structure sets. Separate downloads are available for Windows, macOS and Linux.

## 1.6.0

- Endurance `0.6.0` adds climbing picks, safety tethers, zipline trolleys and stopper rings. A tether catches an exhausted climber and wears while the climber hangs and recovers stamina.
- Targeted sliding rings show an outline. Pick Block selects deployed ropes, pitons and rings. Survival requires a matching item in the inventory.
- Climbers can carry a loose end to a second support, pay out rope on the way and adjust tension at either knot.
- Reinforced climbing gear lasts twice as long. Reforging can lower the cost of climbing and braking or speed up recovery on a tether.
- Climbers hang under the rope, alternate hands without stretching their arms, hold the trolley in front of them with both hands and hang from one arm on a wrench. The wrench swings briefly during acceleration and braking. A fast fall extends rope reach to three blocks.
- Looking away stops the climb and keeps one pick planted, even when looking back. Ordinary picks grip masonry. Deepslate, obsidian and metal blocks require two reinforced picks.
- Pulling up starts half a second after catching a ledge. Ladder edges no longer catch climbers.
- Worn tethers follow the body and stay at the waist while crouching. A compact double clasp leaves more of the rope in view. An animated climber demonstrates gear in Ponder.
- Redstone dust turns Energizing Elixir II into three minutes of Stamina Efficiency.
- Reforging recipes show the effects of each quality, including those for climbing gear.
- Evasion `0.1.0.alpha.8` adds a revealing device. One dose of powder removes both forms of invisibility within six blocks for ten seconds.
- New Ponder lessons cover climbing gear, rope tension, smoke generators and the revealing device.
- Ponder no longer draws its key prompt during background recipe indexing. Rope close to the camera fades during a descent.
- Smoke generators save distance, radius and mode together. In emergency mode, a rotating shaft triggers a burst every ten seconds. Each burst costs 500 mB of smoke mixture or 4,000 mB for an advanced generator.
- Sky Fauna `0.1.0.alpha.8` adds calves and rare giant whales. A giant's tail can launch a rider about 100 blocks up. Rays follow cliffs in single file and cloud jellies pulse in sequence.
- The stone and cherry giant previews have rocky flanks, sculpted fins and tails, walkable backs and pools to swim in.
- Operators can summon a swimming adult whale, giant, calf or family for inspection.
- Giant sky ray and long-necked flyer fossils can appear in new chunks. Terrain checks keep outposts, camps and fortified villages off steep slopes and leave space around underground oak cabins.
- Fixed a freeze when leaving an area with Create redstone links in different chunks.
- Vegetation patches leave village masonry intact. Basalt pillars no longer grow through giant ray or long-necked flyer fossils.
- Held Models `0.1.0.alpha.9` adds optional hand models for both sets of climbing gear. Each tool has a separate inventory icon. Tool highlights, Tide fish contours and instrument faces have been corrected.
- Held Models now loads 739 third-party items independently. The pack keeps its four additional models and the global switch.
- Disabling a 3D model restores the original grip in Punchy, including the position of the hand holding a bucket.

### 1.5.1

- Endurance `0.5.0` adds reusable ropes, iron pitons and sliding rings. Several players can share a rope.
- Players can grab a rope within two blocks, swing and switch to a nearby rope. They can cross spans inclined up to 45°.
- Climber reduces stamina costs for hanging from and climbing ropes by 10%.
- Short characters no longer catch the edge when jumping up one block.
- Rapid glider descent now defaults to Left Shift.
- Rangers can learn Slipstep and Aimed Blink independently after Disengage. The Ranger point cap increased from 48 to 59.
- Aimed Blink has a range of 16, 20 or 24 blocks by rank. The reticle warns of a fall. Blinking into open air preserves fall distance.
- The Slipstep Phial and all three Blink Phials are unavailable in Survival.
- Evasion `0.1.0.alpha.7` adds Revealing Powder, which dispels Invisibility and True Invisibility for everyone in range.
- In Survival, knives stuck in blocks can be recovered for one minute.
- The Evasion command namespace changed from `smoke_screens` to `evasion`. A world backup is required before updating. Rollback requires that backup and the previous pack version.
- In Sky Fauna `0.1.0.alpha.7`, a whale tail flick launches players 15 blocks up. The updraft slows descent on a Basic Glider and lifts Woven and Reinforced Gliders.
- Fresh whale remains contain 72 meat blocks and 18 blubber blocks. Giant whale skeletons generate on the largest islands in new chunks. Ordinary fossils are about half as common.
- Held Models `0.1.0.alpha.8` adds 3D models for climbing gear, Revealing Powder and Blink Phials. Fixed flickering on trident prongs.
- Updated the models for hammers and tools made of Aeternium, Thallasium and Cincinnasite.

## 1.5.0

- Endurance `0.4.0` catches ledges by holding Jump or pressing it again in midair by default. Catch mode and the catch and assist keys are configurable. Controls appear on the first five hangs.
- Climbers breathe and move their feet while hanging. They shift their weight with each reach, cross fences from narrow supports and pull themselves aboard moving ships. Both players hold their assist keys for a faster lift. An exhausted climber has about five seconds to accept help.
- Grappling hooks catch moving whales and chains bend around their bodies. Reeling in at a clear edge lets players climb aboard.
- Sky Fauna `0.1.0.alpha.6` adds eleven whale forms with distinct fins, tails and habitats. The Badlands mine uses vanilla minecart, rail and dead bush models. Moving whale surfaces provide steadier footing. All 26 forms have more varied terrain and growth. The Exposure journal now rewards photos of each new form, a pod answering its leader and a whale escorting a ship. BetterEnd biomes may be distributed differently in new End chunks. Existing chunks keep their terrain.
- Refined hand models make shovel blades, brush bristles, chisel edges and the tips of garden trowels easier to see. The measuring tape extends farther and small items sit higher in hand.
- The LittleTiles chisel settings now open and save without an error.
- Climbers can pull up onto stair roofs. The right ring shows preparation and progress for both players during a rescue. Solo climbs start more slowly. Fence vaults keep their speed.
- Firm Grip, Light Step and Climber each cost 3 Survival points and reduce stamina use for their activity by 10%. The point limit is 64. Ground jumps cost 5 stamina before discounts.
- The Mods screen now shows icons for Endurance, Sky Fauna, Evasion `0.1.0.alpha.6`, Held Models `0.1.0.alpha.7` and the pack companion.

### 1.4.8

- In Sky Fauna `0.1.0.alpha.5`, whales can swim out of tight spaces where they used to get stuck moving from side to side.
- Endurance `0.3.0` gives each glider a distinct shape in the inventory, in hand and in flight. The hand gripping a folded glider is now visible in first person. Crafting a glider with a banner consumes the banner and copies its background and pattern to both wings. Dyeing and upgrading preserve the pattern. One level of cauldron water removes both dye and pattern.
- Evasion `0.1.0.alpha.5` adds dye mixing for handheld smoke. Washing one item uses one cauldron water level. Create Big Cannons gains a smoke autocannon round that leaves a harmless cloud with a radius of 2.5 blocks for four seconds. Repeat contact refreshes the cloud without increasing its density.
- Creative mode and EMI show both Vitality Elixirs and their ingredients. Each elixir permanently adds 250 stamina when taken in order. All four items are marked as unavailable in Survival. Brewing and ingredient drops remain disabled. The client and server require the same Endurance update.
- Vanilla Superflat is available when creating a world. Islands remain the default. Newly generated large land islands have rounded edges, including those near a larger neighbor. Exposed mineshafts retain their walkways without stray floating floorboards.
- The smithing table salvage hint appears only in Jade’s expanded tooltip for items with salvage results.
- Tooltips in Ponder categories appear above item icons.
- End Forge tooling shows its central slot in hand. Farmer's Delight knives and three Hybrid Aquatic tools fit in the first-person view with and without Punchy. MineColonies assistant hammers have more distinct heads and collars.

### 1.4.7

- Endurance `0.2.0` adds interchangeable hook handles, a low stamina warning and rapid glider descent while the chain payout key is held (Left Ctrl by default). The client and server require the same update.
- Sky Fauna `0.1.0.alpha.4` lets players land on swimming whales and walk on their backs. Fins stay attached as whales swim. Plants stay rooted as they sway, even with Wild Vanilla enabled. Thin walls no longer protrude from whales’ backs. A calm whale may sing in response to a goat horn or three notes played by hand within two seconds. Whales can back away from obstacles to turn.
- Moved 3D models for Endurance hooks, loose parts, chains and folded gliders to Held Models `0.1.0.alpha.6`. Each hook’s setting also controls its thrown head and chain. The handle retains its appearance after a throw in both modes.
- Held Models replaces the last eight Refined Tools models and improves the view of buckets, cups, the track layer’s bag and both kits. Refined Tools must be disabled when upgrading. Modefite and Puzzle are still required.
- Fixed scrambled skins on MineColonies barbarians, pirates and drowned pirates with Armory Conglomery. Raiders’ bodies no longer show through armor as they turn, and pirate captains’ hats no longer cover their faces. Fungi Delight cows use their own skin layout. Domestic ducks from Fowl Play now show their inherited plumage.

### 1.4.6

- Endurance `0.1.2` keeps the hook head and chain bends aligned with moving Sable ships. Reeling in and paying out chain now account for the moving anchor. The new hook network protocol requires updates on both client and server.
- Held Models `0.1.0.alpha.5` adds hand models for tools and swords from stone through netherite, the three vanilla rods, brushes, shears, name tags, firework rockets, flint and the flint and steel tool. With Punchy, name tags swing from the character’s grip, and the flint and steel animation shows the opposite hand striking the steel with flint.

### 1.4.5

- Held Models now supplies its own wooden tools and sword in hand. The wooden axe keeps Punchy's toss and catch after stripping a log.
- Generator smoke forms a denser trail. The renderer skips sections outside the camera view.
- The pack downloads Evasion `0.1.0.alpha.4`, Held Models `0.1.0.alpha.4` and Sky Fauna `0.1.0.alpha.3` from GitHub Releases.
- Mods load in sequence to prevent intermittent Create registration crashes at startup.

### 1.4.4

- Updated Smoke Screens to `0.1.0.alpha.3` with smoke bombs, different cloud sizes and durations, dispersers and its own Creative tab. Smoke arrows are visible on the drawn bow. The Smoke Arrow talent unlocks arrows and bombs.
- Updated Held Models to `0.1.0.alpha.3` with optional hand models for smoke arrows and bombs.
- Fixed first-person items appearing in MakeUp Ultra Fast water reflections.

### 1.4.3

- Sky Fauna keeps the fifteen established whale forms and their swimming animations. A struck whale flees briefly. Fresh skeletons follow the whale’s heading and contain six meat blocks and three blubber blocks across the ribs. With Sable they settle slightly and remain suspended. Ancient fossils remain fixed.
- Sky whales sing one of three phrases, cry out when struck, and give a fading call when they die.
- One blubber block cuts into nine pieces. Blubber can coat copper and is an ingredient in candles, torches, stew, fried pita and soap. Cloud jellies drop gel for a light, and adult rays drop fillets.
- Raw and cooked ray fillets supply protein in Nutritional Balance.
- Held Models extends Refined Tools 3.0. Held models can be configured by category or item without changing inventory icons. Milk fills the bucket with a flat white surface, and powder snow forms a mound.
- Updating from 1.4.2 requires a world backup. Rolling back requires restoring that backup with the matching pack version.

### 1.4.2

- The pack includes Smoke Screens, Sky Fauna, and Held Models. Smoke arrows, sky rays, and cloud jellies carry over in existing worlds.
- Rain uses clean textures and falls in exposed air between islands.
- The Corpse menu displays worn accessory models and shows item details on hover. Transfer Items returns each accessory to its original Curios slot if it is free. If the slot is occupied, the accessory moves to the player’s inventory or stays on the body when the inventory is full.
- The Temperature entry in the Field Guide’s starting island chapter offers a one-time thermometer reward through its reward icon. Right-clicking in the air shows the local temperature. A right-click while sneaking equips the thermometer on the belt to display body temperature.
- Distant islands hide auroras when MakeUp and Distant Horizons are both active.
- Buckets hang by the handle in third person. Seahorses are visible in their buckets.
- Fixed placed models for Weavers Paradise plush toys. MakeUp shows their dye effects and patterned flags. Plush toys with the Negative dye now darken at night.

### 1.4.1

- Endurance now supplies stamina, paragliders and grappling hooks. Thrown hooks travel in an arc and can catch while falling. The chain bends around corners on terrain and moving ships.
- Crafted handles fit copper, iron, gold, diamond and netherite hook heads. Existing hooks, heads and hook enchantments migrate to Endurance.
- Opening a paraglider recalls an unanchored hook.
- Stamina can be disabled in Endurance’s singleplayer profile settings or the dedicated server’s Endurance config. Hooks and gliders still work.
- Selected resource packs stay enabled when the game starts on Wayland without X11.

## 1.4.0

- The craftable basic glider has two upgrades. Better gliders travel farther and descend more slowly. Upgrades preserve name, dye and reforge.
- Gliding draws from the same stamina reserve as running, swimming, climbing and hanging. Brewed elixirs refill stamina or provide a temporary reserve.
- The Use control folds and reopens the glider. At zero stamina, short emergency openings alternate with longer falls. Landing with an open glider prevents fall damage.
- Woven and reinforced gliders rise in updrafts above fire, a lit campfire or an active geyser. A basic glider slows its descent in the current.
- Existing gliders become woven gliders, and old elixirs keep their effects. Spirit Orbs and deity statues are retired. Survival progress and earned permanent bonuses carry over. Updating requires a world backup. Rolling back requires restoring that backup with the matching previous pack version.
- In flight, the character holds the control bar with both hands. The three-dimensional canopy is visible when looking up. The inventory keeps a flat icon for each tier.
- The Creative inventory lists all three gliders under Tools and Utilities and both canopies under Ingredients. Gliders, canopies, mixtures and elixirs have new inventory sprites.
- The stamina ring fills and drains smoothly. Both forearms are visible when looking up in flight. Gliders descend at distinct rates and stay open when leaving a campfire updraft.

### 1.3.2

- Farmer’s Delight recipes accept MineColonies crops, and its cooking pot can prepare colony dishes.
- The copper grappling hook recipe combines forged copper blanks, a chain and a stick.
- The Terralith Old Refinery appears less often in newly generated terrain.
- Walking keeps grass, dirt and paths intact. Shovels can still make paths.
- Ordinary water drops play a single sound when they land.
- Distant terrain fills in during exploration. Full background generation is optional.

### 1.3.1

- MineColonies racks, graves, warehouse and citizen inventories, and recipe teaching screens use the Island Atlas palette.
- Cows, pigs, chickens and sheep use Fresh Animations models that match the coats they inherit through Animal Husbandry.
- Armory Conglomery shoulder pieces sit over slim arms, and the left cuff follows the correct texture orientation. Equipment without Armory textures uses its own armor model.
- The equipped character in the inventory has the same body proportions as in the world.

## 1.3.0

- Plants look fuller, and small flowers, clover and stones appear on natural surfaces.
- Remodeled field crops, including onions and cabbage, have distinct growth stages.
- Creatures have new details, and containers, boats and minecarts have new animations.
- Remodeled vanilla armor shows smithing trims.
- The new cake model changes with each slice eaten.

## 1.2.0

- The ordinary bow supports close-range practice. Steady Aim speeds up the draw, extends range and reduces spread.

### 1.1.1

- The stone Overgeared anvil supports forging. The iron anvil also supports repairs and reforging. Icon tabs switch between modes. Existing vanilla anvils convert to the Overgeared workshop.
- The Overgeared anvil opens End forging with End tooling and BetterEnd hammers. Existing BetterEnd anvils can be exchanged for their tooling.
- All four iron ore variants require a copper pickaxe or better, and Jade shows the right minimum. Jade also shows steel for obsidian. Copper and steel pickaxes respect the netherite-tier requirement for mithril.
- Forging a FluidLogistics copper bucket on a stone anvil takes five copper ingots.
- A disposable stone bucket made by knapping can carry a water source to crops.
- Picking olives and leading livestock with food held in either hand grant Farming experience.
- Removed Spirit Orbs from survival loot and retired their exchange for Survival experience.

## 1.1.0

- Sprinting and jumping grant a small amount of Survival experience. The field guide marks Survival Talents complete after the first purchase.
- The grappling hook uses the held item’s three-dimensional head in flight and while anchored.
- Cow and goat previews in EMI show the default coat until genetics are available.
- Cooking raw hides from cows, horses and other ordinary leather-producing animals yields leather.
- The Overgeared knapping grid produces single-use stone cups. Cups fill at a water source, and a furnace purifies the water. Cups stack to three.
- Training unlocks harvesting and replanting ordinary beds with the Use control. Untrained harvesting yields less food while leaving planting stock, and trained hand harvest can yield more.
- Selective Breeding unlocks pairing eligible livestock with a Fertility Potion. Brushing gives Farming practice, and trained players improve the result.
- Cooking mastery unlocks warming broth and restorative soup. A heated Create mixer can make warming broth with an extra ingredient.

### 1.0.2

- Landing-site keepers are protected from ordinary damage, including in existing saves where they are still present.
- Restored normal item icon sizes after placing accessories while keeping the pickup animation.
- Spellcasting now uses a single first-person hand renderer.
- Reduced excess grass brightness in the shadowless MakeUp Ultra Fast profile.
- Shift-clicking coal moves it into the fuel slot when there is room. The coke recipe remains available.
- Limited the Forgotten Ruins map search when opening mineshaft loot chests and minecarts.

### 1.0.1

- Long descriptions on the character creation screen scroll over the same blue background as short descriptions.
- Axe strikes above the base of an intact rooted trunk can fell the whole tree.
- Loose stone fragments from This Rocks! can be converted into Overgeared knapping stones.
- Flint takes priority in either hand when used on stone.
- Completed milestones show a green check on the Skyfarer’s Field Guide map.
- Existing `1.0.0` worlds can open in `1.0.1` with their builds, inventory and progress. Updating requires a world backup. Rolling back requires restoring that copy and opening it with `1.0.0`.

## 1.0.0

- Carried items are recoverable at a reachable respawn point after a fall into the void, or aboard the moving ship where the player died.
- World creation supports the Island type with automatic BetterX dimensions.
- Earned practice points appear above the crosshair. Nearby awards share one notice and sound.
- Unavailable items appear in EMI searches, and existing stacks show their status.
- MCA Reborn equipment and tools from Better End and Better Nether have three-dimensional models in hand. Closed books show their bindings and page edges.
- Structurize tools, the Luminous Nether axe and tome, and the companion’s poison dart and field repair kit have three-dimensional models in hand.
- The placed Fowl Play bird feeder shows its fill level. Its tray leaves neighboring block faces visible.
- Better End hammers lift the striking arm for overhead blows in third person. The MCA Reborn scythe rests at an angle and sweeps with both arms. The Staff of Life has a longer shaft and an exposed crystal crown. The whistle shows its mouthpiece. The field repair kit shows tools in a leather roll in the inventory and in hand. Poison darts show their 3D model in flight.
- Display Delight dishes use the matching bowl texture for their particles.
- The End Stone Smelter uses the Island Atlas furnace layout and labels. The Chalk Box uses the Island Atlas palette. The character sheet keeps practice rates legible at large GUI scales.
- Fixed Refined Tools cutout shaders failing to load with Veil and the duplicate Aspect Alchemy cauldron registration in Jade.
- Natural snow starts at Y=0 in the Overworld. Stair snow sits clear of the surface and grass carries its snow as it sways.
- Dawn mist forms over water, spores appear near mushrooms and dust curls rise from dry ground.
- With Crop Comparison, an AgriCraft magnifying glass identifies nearby plants of the same species with higher Growth.
- Charred logs, planks and wooden details retain their original species.
- Ship movement stays ordered while Sable loads the tracked ship.
- Wandering traders save when an Iron’s Spells ’n Spellbooks roll produces no curio.
- Added three-dimensional hand models for Chalk tools, the Tide Fish Satchel, Exposure albums and stand, the Ominous Conch, Diamond Grit Sand Paper and more guidebooks.
- The Exposure album inventory, Legendary Survival Overhaul body health panel and Luminous Nether ritual and Pottergeist inventories use the Island Atlas palette.
- Restored calcination oven transitions and the baby snail’s seated pose. Fixed missing slime and Link Relay texture references.
- Restored heavy-chain sounds, the salt-pillar sound and biome music references. Buoy hit particles use a wood texture.
- Added a complete client ZIP for manual installation from the GitHub release.
- Added craftable Smoke Arrows. The Ranger’s Smoke Arrow talent allows an ordinary bow to fire them, creating a dense screen that billows out, blocks sight and slowly dissipates.
- Weavers Paradise adds harvestable plants and craftable, dyeable clothes. Clothing worn in separate slots protects against heat and cold.
- Workshop parts have distinct shapes, and blanks show how far they have been heated.

## 0.19.0

- Wheeled, tracked and walking vehicles can be built independently from parts specific to each type. Wheel sounds follow the road surface.
- Cargo boats can be built with floaters and unloaded at a shore or a player-built dock.
- Cargo lifts move goods between floors, and a shaft on shore can drive a docked winch.
- Added metal walkways, handrails, lamps and folding or sliding doors for ports and vehicles.
- Bridge and pier sections can be repeated from a pattern using survival materials. Shaft-powered cobblestone production supplies building projects.

## 0.18.0

- Added slopes and panels for airship hulls and glazing with matching doors and hatches for cabins.
- Modular cockpits and compact joysticks provide independent steering and thrust controls for airships.
- Airships can carry hinged ramps, articulated drives, reversible engines and colour-coded ropes.
- Added casings for working machinery and large fans, flywheels and diagonal girders for workshops.
- Added wiring, an electric pump and a positioning servo for brass-era workshops.
- Fixed a client crash when lighting updates arrive for an unloaded part of an airship.
- The ship hinge and the borehead bearing use different crafting patterns.

## 0.17.0

- Sprinting, swimming and gliding draw from the same stamina reserve.
- Climbing, unsupported hook use, ship grips and rope rides draw from the same stamina reserve.
- Food deficits reduce available stamina and raise the cost of travel.
- Survival practice unlocks talents for health, stamina, melee strength and resistance.
- Goddess Statues exchange Spirit Orbs for Survival experience. Previous permanent upgrades and stored essence convert into Survival points.
- Poisoned Shot adds an option to the ability wheel for poisoning an ordinary arrow.
- Character creation shows race, class, subclass, and profession contributions on their own pages, with the combined result on the review page.
- Travel uses no stamina in Creative. Carrying a sprint into a free fall costs no stamina.
- Each Deep Reserve rank increases stamina for every race.
- Steady Effort becomes available after Deep Reserve III and reduces stamina costs by 15%.
- The character reaches for the bar when hanging from a ship handle in first and third person.

## 0.16.0

- The clothcrafting station supports cutting pieces and sewing leather gear, scarves and robes. Tailoring talents unlock advanced patterns and quick sewing.
- Shepherds sell wool thread and cloth. Both can also be made at home.
- Metal tools, weapons and armor from more mods can be forged or assembled from forged parts.
- The Pyrium Staff is assembled from a forged part. Its held shaft has a solid model and keeps the animated orb.
- EMI links each garment’s pattern to its cutting recipes and back to the matching garment.
- EMI shows the required hits and anvil tier below the forging grid.
- Reorganized the Field Guide’s island, workshop and flight entries and redrew the five tailoring talent icons.

## 0.15.0

- Village residents offer errands, and the character sheet journal tracks progress.
- Added working landing sites with keepers, flight supplies and personal waypoint directions.
- Red distress signals mark stranded residents who need emergency supplies.
- Rescue camps have sloped shelters and red pennants. Basic landing docks have shore-side shelters, braces and mooring fittings.
- Airships can carry physical freight between named island stops.
- Raids on established MineColonies colonies can break wooden doors and leave ordinary blocks intact.
- The Journal shows objectives and recent outcomes and allows eligible work to be abandoned.
- Keeper dialogue text stays sharp when menu background blur is enabled.
- Added optional automated journeys for rescue, resident errands, keeper waypoints and freight in an isolated Minecraft client.

## 0.14.0

- Added BetterEnd habitats across the outer islands and two kinds of sky whale.
- Observation posts and field shelters offer supplies and can be located with Explorer’s Compass.
- Thallasium equipment supports forging and reforging. Reforged BetterEnd hammers can save wear while forging.
- End ships and End Castle vaults contain expedition caches. Elytra keep their names and enchantments as keepsakes, with item flight disabled.
- Loaded airships and their pilots can travel through ordinary End portals.
- Built airships appear farther apart in newly generated terrain.
- Grass, leaves and underwater plants sway gently, even in storms. More grasses, vines, mosses and water plants bend when brushed, and the linked parts of tall moss and kelp move together.
- Fixed trade previews accessing the client world’s random generator off-thread.
- Added handheld 3D models for eleven MineColonies tools and weapons. The MineColonies spear has a single point in the hand and in flight.
- Added Better Combat attacks for 31 modded melee weapons and tools, including the MineColonies spear and BetterEnd hammers. The cardboard sword uses a combat animation and keeps its single-target knockback.
- MakeUp Ultra Fast 9.6 stays active in the End and draws BetterEnd’s sky layers.
- Fixed an Immersive Enchanting warning about MineColonies’ Raider Damage enchantment. Pack builds now check for missing costs for modded enchantments.
- Fixed a server crash on reopening a single-player world when MCA Reborn still had villagers queued from the previous world.
- The Pharaoh Scepter can cast Firebolt for mana as soon as it is found. It uses a short staff motion, and the desert camp pharaoh can drop it.
- Flowering shrubs grow on newly generated small outer islands, in End barrens and Dust Wastelands and on the rocky surfaces of Painted Mountains.
- Added held models for the MineColonies clipboard, quest log and colony atlas, plus work motions for the forest tool, hive tool and scan analyzer.
- Restored the slingshot’s native first-person draw.

## 0.13.0

- Players can talk, trade and develop relationships with MCA Reborn residents in island villages and isolated dwellings.
- Fixed chunk generation stalls caused by seasonal weather lookups when exploring island sites.
- Townstead adds equipment for village workrooms. Cooks prepare food and shepherds collect wool.
- Players can found a MineColonies colony or claim a naturally abandoned spruce colony. A warehouse and courier supply builders. Colony raids are disabled.
- Worlds with structures offer Land Village and Ruined Colony starts. The ruined start leaves the Town Hall unclaimed.
- The Field Guide covers island settlements, staffed workrooms and colony supplies.
- Reforging now supports the MCA Reborn scythe and Staff of Life, and the Townstead scarf. Better staff grades can save a use on successful revival. Better scarves add cold resistance when worn on the head.
- The GitHub archive downloads third-party files from their original hosts during import.

## 0.12.0

- Added Nether biomes and discoveries from BetterNether: New Dawn and Luminous: Nether.
- Reforging now supports BetterNether tools and armor, the Cultist Axe and the Executioner Cowl.
- Desert gear and cooling drinks protect against Nether heat. A redstone-powered ground Ice Box also provides cooling.
- Pale melon slices and purified water make a cooling melon drink.
- All ten Luminous: Nether rituals are available. Night preserves the world day and seasonal calendar, and Sanctuary checks the Overworld return point before moving the player.
- In Nether caverns, lava whales appear above open lakes and basalt whales over exposed basalt.
- Ship parts can pass through an ordinary portal for assembly in the Nether, where the ship can fly locally.
- The new Nether chapter of the Field Guide covers supplies, camp cooling, rituals and flight.
- MakeUp Ultra Fast blends distant Nether terrain into the surrounding fog when Distant Horizons is active.
- Gloomwood, bleached Gloomwood and Ash Leaves use the same layered models as Better Leaves.
- The Immersive Enchanting table applies Soul Cleave and recognizes the BetterNether curses.

## 0.11.0

- World creation includes a starting season choice. The calendar opens from the inventory and shows the saved world season.
- Outdoor crops and AgriCraft beds follow the same seasonal rules. A lit, enclosed greenhouse protects crops from the outdoor season.
- Supported meals can be served on furniture, decorative flowers can be bred and clipped, and stone or brick foundations protect earthen paths.
- Outdoor baths, birdhouses and empty nests attract nearby wild birds. Robins make short seasonal flights in loaded areas.
- Brewer and Enchanter are available as starting professions. Manual brewing earns practice, and recipe mastery unlocks longer or stronger potions.
- The Ranger’s Poisoner talent allows characters to prepare a hit, coat a dagger, throw poison darts or brew longer-lasting splash poison.
- The character sheet shows health, mana, a full learning rate chart, and starter item and identity tooltips. It links to searchable Skills, Appearance, Talents and Abilities. A learned active talent can open the wheel editor with that ability selected.
- The calendar also opens in Creative and Curios inventories. Hovering over its marker shows the current season and time left.
- Appearance allows changes to hair, ears, facial hair, markings and other cosmetic details after character creation. Ranger Talents shows practice and progress to the next point.
- Wild wheat uses ordinary seeds, and genetic seeds show crop seasons. Magic practice appears in the experience gain list.
- Loose items automatically fill matching carried stacks. Shift-clicking specialist armor shows its missing training.
- Starting locations include an ordinary, mountain or low island, a land or sky village, or a pilotable airship. Airships can start docked or in open air.
- The Animals page on the character sheet lists active companions, their health, combat stats and suitable food. Companions can be named there, and injured companions can be fed by hand.
- Classes learn some combat skills more slowly. Elves, dwarves and goblins each learn one profession more slowly.
- Cooldown rings stay clear of icons and slot numbers. Beastmaster summons give an audiovisual cue. Both orders also reach nearby tamed wolves, and Focus Attack accepts wild creatures.
- Open clothing and headgear leave unobstructed character details visible. Summoned companions and standing tamed wolves can follow from the ship once the player reaches safe shore.
- The open-sky starter ship can be recovered when it moves into unloaded storage before the first login. Lost cargo balloons move smoothly between position updates.
- Seasonal instruments, tools and the Seasons Chronicle have three-dimensional held models.
- With Carry On, both hands support the carried block or animal in first and third person.
- Active summoned companions survive saving and reopening the world.
- Fixed a client crash when Ecliptic Seasons reads chunk data during background rendering.

## 0.10.0

- Character creation offers Warrior, Ranger and Mage and compares the two subclasses of each. A selected subclass grants a starting ability or spell and extra practice for its characteristic actions.
- Warrior, Ranger and Mage use separate talent pools. The balance overview shows every class, profession and tool pool, including zero balances and deficits. Equipment tooltips show the required training.
- Triple Shot fires three arrows a quarter of a second apart. Duelist Sidestep lets the character step aside after a successful parry. Smoke arrows are available for testing.
- Summoned animal companions take orders from the ability wheel and can travel as a persistent group on a paid Waystone trip. A Beastmaster starts with one fox.
- A Mage starts with Magic Missile and Heal. An Elementalist also starts with Icicle, and a Necromancer with Blood Needles. Magic Access opens four directions with different spell groups.
- Successful scroll casts unlock spell study at an inscription table. Higher-rank scrolls can then raise that spell's personal rank. Selected talents let Frostwave extinguish fire, Blood Needles heal a summoned undead ally, Arcane Shackle wait for a target and Oakskin protect an ally.
- Knotted Thread refunds paid talents across all pools. An Identity Seal changes one identity choice and refunds paid talents. Both apply a 10% penalty and preserve practice and completed spell study.
- Added training for faster or more careful dismantling and a field repair kit that uses matching material. A prepared Animal Lure calls nearby livestock. Tool-handling practice funds its own pools.
- Fixed concurrent atlas registration when Aeronautics and Ponder load client resources.
- The repeat-study list stays sharp. The talent window remembers the active section and subsection when reopened during the same session.
- Successful scroll casts show first-study progress above the hotbar. Completing study or raising a spell's rank shows a notification.
- The Move Matching Items button sits beside the other inventory controls at the inscription table.
- Companion commands explain why they cannot run, including when the player is in Creative mode. The wolf talent icons show a recognizable wolf head.
- Manual resource reloads show elapsed time while loading is still in progress.
- Ordinary, tipped and spectral arrows are visible in flight and after landing.
- The Farmer starts with a stone hoe.
- Carrying a rope connector or winch breaks its connections. Once placed again, it can be connected to a new rope.
- The Field Guide and nine other closed 3D books use the Fishing Journal grip.
- A bow technique draws the equipped bow and releases a fully powered shot. Switching bows cancels the draw.
- One, three and five deficient nutrient groups apply separate cumulative status effects: −3 attack damage, −20% movement speed and −30% mining speed. Sugar counts toward the thresholds.
- All three dietary penalties show an infinite duration while active. Hovering over an effect in the inventory shows its penalty.
- Nutrient levels lost while using up saturation survive saving and reopening a world.
- Changing nutrient levels with a command immediately updates the active dietary penalties and the nutrition display.
- The visible first-person body uses the player model's animations while following the camera when walking, falling and flying.
- Fixed a first-person rendering hook that could prevent the client from reaching the main menu.

### 0.9.2

- Warriors can choose Defender or Berserker, with a starting talent and extra practice for shield blocks or heavy-weapon hits.
- Blocking with a shield allows a shove against the attacker. The wider shove talent pushes nearby enemies in front.
- Last Stand rewards one fully charged melee hit after the player survives a blow that drops health below 35%.
- In Offensive Stance, landed heavy hits speed up the next heavy swing and the character takes more damage.
- A timed light-weapon parry against a frontal melee hit allows one faster manual counterattack against that opponent.
- Fixed a dedicated-server error when the Wetland Whimsy dagger deals bonus damage in retaliation.
- Fixed a client startup crash when Better Combat loads the new melee timing hooks.

### 0.9.1

- Abilities can be prepared in three wheels with eight slots each. Pressing 1, 2 or 3 while holding the wheel key switches wheels. Existing slots appear in wheel 1. Copies of the same ability share its cooldown.
- Dash and Disengage recover independently. Either technique is available as soon as the other movement ends.
- Advanced weapons and shields are slower before training. Untrained heavy armor also slows movement more.
- Melee, Ranged and both armor skills grant their first Combat point at level 3. Basic melee and defense talents give larger bonuses.
- Full Windward adds more arrow damage at range. Full Duskstride gives a stronger speed burst after a charged light-weapon hit.
- Distant Horizons keeps more vertical detail in distant islands and overhangs, including when viewed through a spyglass.

## 0.9.0

- The Skyfarer’s Field Guide teaches pack-specific steps from stone knapping to a first flight. Its Island Atlas chapters show every step and its prerequisites. The book has a flat inventory icon and a 3D model in hand.
- The field guide’s About the Pack tab opens directly to the introduction. Hovering over a map icon shows the step’s name. Clicking it shows how the step leads to the next milestone.
- The guide fits each route map to the chapter when it opens. Arrows show the direction through turns and branches. Workshop and airship articles include more crafting diagrams.
- Nine learned martial techniques share the ability wheel. Dash and Disengage accelerate and brake along the ground. Dash opens a stronger light-weapon hit and Disengage cushions the next melee hit.
- Combat talents restore full handling for advanced melee weapons and shields. Light and heavy armor each have their own proficiency.
- The Windward ranger set and Duskstride rogue set have distinct inventory icons and stronger specialized movement, defense and full-set effects.
- The largest islands are farther apart and vary between broad shelves, ridges and crescents. Sky Villages are farther apart in newly generated terrain.
- Talent branches descend in Ranged, Defense and Light Weapons, with clear prerequisite links. Tool proficiency branches descend beside the general profession talents. Talent details explain effects before purchase conditions. Individual spell nodes describe what the spell does.
- Completed hand forging leaves short-lived sparks. Heal, Cleanse and Touch Dig leave brief traces at the casting site.
- Native NeoForge Smooth Scrolling Reforged replaces the Fabric scrolling mod that stopped first-launch Connector preloading.
- Fixed a crash when Iron’s Spells loads its equipment spell list, including during EMI search indexing.
- Companion JAR builds omit empty source directories so local builds match clean checkouts.

### 0.8.5

- Combat has separate views for melee, defense, ranged and light weapons. Profession trees show general and tool talents together.
- Practice with pickaxes, axes, shovels, hoes and shears earns separate points. Spending them under Mining, Building or Farming and Animal Husbandry unlocks full speed. Diamond pickaxes can harvest obsidian before training, and applied enchantments still work.
- The Combat tree has handling talents for the crossbow, Starlight Bow and autoloader crossbow. Each requires its own Ranged level and one point to unlock full speed. The ordinary bow works at full speed from the start.

### 0.8.4

- Better Combat adds timed melee swings and weapon combos. Punchy shows attacks in first person, and Better Combat animates them in third person.
- Kitchen knives and daggers use a jab, side slash and overhead strike. Melee attack volumes follow the view when a Sable ship rotates.
- Reforging bonuses to melee reach add to the weapon's own reach.
- Third-person attacks keep their arm and torso motion with Fresh Animations. Looking up or down keeps the player's feet under them.

### 0.8.3

- Enchanted equipment from the Creeping Crypt, Lone Citadel and Toxic Lair vaults can carry a curse that slows attacks, mining or movement.
- Finished equipment made by hand can rarely gain a curse. A Holy Rune cleanses it at a grindstone while preserving quality and beneficial enchantments.
- EMI shows how to cleanse equipment in the grindstone category when browsing uses for the equipment or a Holy Rune.
- The three new curses have disabled entries in Immersive Enchanting's cost catalog, so joining a world produces no missing-cost warning for them.

### 0.8.2

- Immersive Enchanting replaces random table offers. Chiseled bookshelves hold reusable knowledge, and ancient books from expeditions unlock enchantments through their recorded level.
- Enchanting practice funds a separate mastery tree with an optional branch that reduces the experience cost. Equipment is enchanted one level at a time with materials and lapis.
- Librarians sell ordinary enchantment books through level II. The table copies an Ancient Book for a writable book, lapis, and experience.
- Existing Easy Magic tables become Immersive Enchanting tables and keep their contents.
- Anvils no longer merge enchantment books. Advanced transfers require the corresponding Ancient Book and mastery. Quark tomes respect the normal maximum and existing enchantment levels are retained.
- A Holy Rune in a grindstone removes curses from an item and preserves its positive enchantments and quality.
- Overgeared held models have corrected tool orientation, longer swords, shaped pickaxe heads, and clearer tongs and casting molds.

### 0.8.1

- Overgeared adds stone knapping, metal forging and upgrades from steel to diamond. Flint struck against stone supplies the rocks for stone tool heads.
- Each profession tree has its own tab and talent points. Smithing talents unlock equipment manufacture. Either diamond equipment branch can lead to forging a diamond upgrade template.
- Personal smithing practice and forging execution influence the initial quality of finished equipment. Paid reforging retains its existing prices and odds.
- Reforging can widen a hammer’s exact-hit window or reduce wear on tongs while they protect the player from hot metal.

## 0.8.0

- Broad lowlands on large islands have gentler slopes and wider stretches of walkable ground between hills.
- Some large plateaus have broader stretches of desert, marsh or snowy plains within their existing mix of biomes.
- Moog's desert houses are spaced farther apart and can use nearby level ground. Formations Overworld igloos require a snowy setting around the shelter.
- The branded loading screen uses a fixed dark blue background regardless of the player's loading screen color setting.
- MakeUp Ultra Fast makes weak light from magma blocks easier to see on nearby surfaces.
- Cave generation preserves the roofs of thick island layers, reducing breaks in plains and along slopes.
- Reworked airship cabins, corrected helm orientation and removed the redundant chain at the moored airship.
- Fixed flickering on the flint and steel model in hand.
- B opens the backpack. The new-waypoint and storage terminal shortcuts are unbound by default.
- `.mrpack` exports include the Gold Arch launcher icon and a short pack description.
- Landing decks can now have ten different stops on the island side, including a bivouac, repair bay, freight stage and water stop.
- Eight new abandoned airships include a twin-envelope cargo barge, cliff skiff and salvage tug with a stern derrick, each with its own place to board.
- Terralith's frosted dungeon now requires solid terrain beneath its base to avoid hanging over island cliffs.
- The Undead Crypt requires support beneath its large rooms. Cave generation preserves the rock beneath those rooms and around the Pink Salt Shrine's boss arena.
- Carts, woodpiles, wells and shelters add more stops to newly explored islands. Larger finds are farther apart, and sites require natural footing and a walkable approach.

### 0.7.5

- Some survey camps have a field sign that leads along a short walk to exposed ore on the same island.

### 0.7.4

- Abandoned airships and observation balloons with Create and Aeronautics fittings appear in newly explored skies. A working mooring line and a broken tether mark the ledge approach to one airship. The ladder and the ship approach lead to the same cargo.
- Survey campfires send up signal smoke. Lost cargo balloons drift down and can be collected by hand or shot down.
- Rare study scrolls from challenging expeditions teach Deep Breath or Distraction Throw. Each can be learned once per character, and spare copies can be traded.
- Both study scrolls have new icons and rolled-paper models in hand. The Ring of Invisibility has a visible icon and hand texture.
- Exceptional rings lend Invisibility I or Frostwave I, and an exceptional Pearl Necklace III stores air to share. Hand crafting can produce the exceptional Frostward Ring or necklace, with better odds at higher Crafting levels.

### 0.7.3

- New island terrain can hold widely spaced survey camps with basic supplies, gardens with connected stone walls on level ground, and mossy fox burrows. Lantern-marked landing decks sit apart on open island edges with clear approaches and connected railings. Each type is searchable with Explorer’s Compass or `/locate structure`.
- Ribbits villages bring music and trading to suitable island swamps. Their buildings use a compact layout and short supports.

### 0.7.2

- Gull colonies gather on exposed island ledges. Bats fly out from sheltered roosts at dusk.
- Clusters of hanging roots and long vines grow beneath island overhangs. A few carry a patch of dim light.
- Nearby booms and lightning can startle gulls and deer. Wild deer can grow accustomed to a quiet observer.
- Whale pods sometimes answer their leader's call one at a time.
- A young sky ray can sometimes be seen swimming beside an adult.
- Players and animals leave short-lived footprints on solid surfaces.
- Striking a crystal cluster prompts nearby clusters in the same open pocket to respond.

### 0.7.1

- Small floating islands use a shared surface biome across their connected terrain, including thin edges and islands stacked at different heights.
- Combat, Magic and Professions now earn and spend talent points independently. Existing learned talents move to their own trees.
- Potions no longer yield skill XP. Rewards for combat, personal crafting, repairs, enchanting, harvests, catches and breeding now reflect the action performed.
- Typing the glossary key in inventory search leaves the search open. Ctrl with the glossary key inspects the item under the cursor.
- Reduced MakeUp distance fog and lightened deep shadows under islands.

## 0.7.0

- The character and progression stage brings together races, starting classes and professions, practice-based skills, talents and the shared ability wheel.
- Character creation and the character sheet offer an ear and beard color palette with a live preview. Resetting restores the ear color from the player’s skin or the original brown for beards.
- Equipped rings, necklaces and supported belt accessories are visible when their Curios slot is set to show them.
- Practice XP appears below Jade's target information. Item tooltips no longer show Project MMO's estimated XP awards.
- Talents available to learn have a bright green frame, and learned talents have a checkmark on a dark badge.
- Smooth Scrolling animates chat, lists, creative inventory and hotbar scrolling. Tiny Item Animations animates items picked up or placed with the cursor.
- Animated Inventory shows items moving between slots, including stacks transferred with Shift-click.
- Consecutive attacks with daggers and kitchen knives cycle through a forward jab, a slicing cut and an overhead reverse-grip stab in both camera views. The moves mirror for left-handed players.
- The Large starting island option on the World tab provides a mountainous start with several biomes and nearby woodland. The option is off by default.
- New galleons need clear water and room for the hull and sails. Forgotten ruins need support beneath their platforms.
- Weeds spread into empty spaces on farmland. Water bottles revive wilted saplings with their original growth stage. Fall deposits leave plants and decorations in place, and clearing them reveals the grass underneath.
- Immersive Weathering spreads moss to selected Nature's Spirit and Quark masonry, cracks travertine and chert, and covers Create's cut scoria bricks with snow. Galosphere lichen spreads moss, flowing water leaves red sand below pink sandstone, and lit stoves and lemonstone braziers leave soot.
- Bears can hunt turkeys. Alligators, lions, tigers, snakes and great white sharks can hunt additional prey from the pack's fauna.
- A soft, pulsing halo surrounds the bells of cloud jellies, and the jelly bodies retain shading from the scene.

### 0.6.8

- Hex Casting staves use amethyst from geodes to draw spells. A programmed Cypher, Trinket or Artifact assigned to the ability wheel casts from its own charge.
- Reforged staves help locate a failed pattern. Reforged program carriers report charge and failures. Reforging a jeweler's hammer can save durability and collect drops.
- Characters carry full-length Hex Casting staves near the middle of the curved shaft. Staff heads and bindings vary by material. The jeweler's hammer handle sits across the palm, and Hex books use the same grip as the Chipped Alchemy Book.
- Staff tips stay in view in first person. Scrolls have a partly unrolled edge and the scrying lens has a broad glass bevel. Program carriers have distinct settings, and faceted media phials show their fill level and color.
- The `make model-preview` command renders an offline gallery of held items, sky rays and all four cloud jelly forms.
- Hex movement patterns share a recovery time per target. Blink, Greater Teleport, impulse, levitation, adjustable effect levels and explosions have limits.

### 0.6.7

- Sky rays propel themselves with broad fin strokes, glide through banked turns and defend themselves when attacked.
- Cloud jellies drift in mixed-size colonies with four distinct forms, from a fringed dome to a tall lantern. They turn their bells into a stroke and glide on their sides with their tentacles trailing. Their bells and tentacles sting on contact, and enclosed ship cabins shelter their occupants.
- Sky whales adjust their tail strokes as they accelerate to swim alongside a moving ship.
- Local and CI builds now compile the mod against the same Minecraft classes so they produce identical JARs.

### 0.6.6

- An Identity Seal from exploration chests changes a character’s race, main class or profession. The preview includes an option to refund the old class branch.
- Craftable Knotted Thread allows learned talents to be redistributed. The tree shows affected talents and the 10% penalty before confirmation. New practice can restore lost points.

### 0.6.5

- Character creation includes a profession and one of two peaceful starting talents alongside race and class. Existing characters complete their missing choices and receive their profession kit once.
- Eight learnable profession talents share ten points with gathering. Manually prepared meals can carry their cook's benefit to another player.

### 0.6.4

- Class selection follows race and appearance in the same window. The review screen shows all choices, advantages, drawbacks and combined practice bonuses before confirmation. The inventory portrait reopens the character sheet.
- Warriors, rangers and rogues choose a starting combat talent. Mages start with eight rank-1 spells and a casting focus. Six physical talents are open to all classes, bringing the shared combat budget to 142 points.

### 0.6.3

- Character creation offers humans, dwarves, goblins and elves, with three appearances per race on a stationary preview of the player’s skin. The inventory portrait button reopens the confirmed character sheet.
- Singleplayer pauses during character creation. In multiplayer, the character is protected from damage until the choice is confirmed.
- Races have distinct dimensions, health and stamina. Dwarves resist cold and knockback, goblins fit through one-block hatches when crouched, and elves move and learn archery and magic faster.
- Dwarf night vision and a temporary following light for elves use the same eight preparation slots as spells.
- Chalk marks low and full-height passages. Four freely available loom motifs can decorate banners and shields.
- A worn Amulet of Teleportation grants a preparable 16-block step with a 20-second cooldown. Corrected which necklace drops when its spell power requirement is unmet.
- Accessories with special effects have item descriptions and EMI information pages. Right-clicking equips a held accessory. Items with a use of their own can be equipped by right-clicking in the air while sneaking.
- The character stays visible next to climbing ropes and while climbing them. Enlarging the minimap no longer shares the spyglass zoom key.
- Fixed a world crash when a dropped sapling plants itself. Manual placement still grants building practice.

### 0.6.2

- Mastery paths now have one to three upgrades per stretch. Selecting a talent highlights the route and shows its remaining point and practice requirements.
- Guardian Aid refunds mana for healing a protected ally. Binding Pact refunds mana when the caster’s summon damages a target held by the caster’s roots.
- Each point cap matches its most expensive compatible allocation. Combat and magic share 136 points, and professions have two.
- Added original icons for combat, magic and profession talents. The magic page opens at its root and spell search finds the mastery that teaches a bundled spell.
- Corrected the next-point display when weapon and magic practice together fill the combat budget.
- Fixed an Animal Husbandry cow-loot crash and cooked direct beef and golden beef rewards on burning or lethal magical-fire deaths.
- Interrupted scroll channels consume one scroll if they have already produced an effect.
- The preparation catalogue defaults to learned spells, with a toggle for the full list, explicit unavailable states and assignment-rejection messages.
- Reduced the prepared-spell HUD to an icon and name at the bottom left; the empty-slot message disappears after five seconds.
- Fixed overlapping talent frames and inaccurate selection when zooming out; centering now fits the complete tree.
- Fire spells now trigger cooked death drops even on a lethal first hit. Added missing cooking to 34 creature loot tables and repaired fire-source and enchantment conditions for ash and tallow.
- Rebuilt magic as one 131-node tree with four functional directions: eight starter spells, 33 later bundled spells and 70 individual unlocks cover all 111 spells, with useful improvements between mastery gates.
- Added an independent magic practice curve and staged point rewards up to the shared 136-point combat cap; magic practice alone can fund the complete tree and continues earning points after level 50.
- Magic XP now follows actual discounted mana paid per casting pulse, original mana cost for scroll pulses and one XP for a free recast, without repetition fatigue or source caps.
- Added eight shared preparation slots with manual assignment, clearing and rearrangement from the inventory and Curios, a selection wheel and optional unbound cast, wheel and slot-selection keys.
- Learned spells start at rank 1; inscription-table study consumes one higher-rank scroll only when it improves personal knowledge within the direction's mastery limit. Too-high permanent study remains rejected intact, without downranking or stored future ranks.
- Consumable scrolls need no personal talent, mastery, rank, knowledge, discovery, focus or preparation; their native source, targeting and travel restrictions remain, and they do not teach permanent knowledge.
- Refunded former magic-tree allocations once while preserving physical and profession talents, saved personal spell ranks and preparation; permanent use requires relearning the new unlocks.
- Enabled Recall scrolls and fixed one-scroll consumption when a successful dimension-changing cast clears its native casting state.
- Spell books are required equipped focuses that keep their bonuses while personal preparation replaces book capacity. Knowledge and slots persist through death, relogging and dimension changes; earlier book inscriptions do not grant personal knowledge or talent points.
- Kept native Eldritch Manuscript discovery requirements alongside the seven Eldritch spell nodes.
- Enabled Angel Wings as temporary elytra-style flight, capped at 50 seconds after bonuses with at least 120 seconds between activations.
- Enabled temporary Portal pairs within one dimension and 128 blocks, lasting 20, 40 or 60 seconds by rank with a 60-second cap and at least 180 seconds between completed pairs; disabled the Portal spell's permanent frame links.
- Included the shader settings and combat talent data required by quality checks in the owned mod's source archive so it can build outside the repository.

### 0.6.1

- Added Project MMO practice skills: Melee, Ranged, Magic, Gathering, Crafting, Smithing, Building, Farming and Cooking grow through personal work up to level 50, without item restrictions or level loss on death.
- Added Pufferfish's Skills combat and profession talent trees with first melee, protection, magic and gathering branches; every five skill levels give one talent point.
- Crafting food and taking cooked food from a furnace train Cooking, taking other smelted items trains Smithing and every spell cast trains Magic.
- A Skills button in the inventory opens a scrollable panel beside it in place of the recipe book that groups combat and profession skills and moves EMI's sidebar aside; the on-screen level list is hidden by default, Project MMO keys appear in Controls, and the panel, its button, the nutrients button, talent tabs and talent frames use the Island Atlas style.
- Talent navigation separates Combat, Magic and Professions, centers each page, supports search, zoom and panning, and shows talent details before learning; Combat and Magic retain one shared budget.
- Inventory skills have wheel scrolling and a draggable scrollbar; skills, nutrient and talent buttons also appear with Curios, which keeps sorting below the crafting grid and replaces the skills panel. Talent opening and shader toggling have no default key.
- Inventory buttons are smaller and stay above the offhand slot, with the same nutrient icon on both inventory screens; closing talents or nutrients returns to the inventory. Talent and preflight content stays sharp when menu blur is enabled.
- Project MMO admin level and XP edits now persist for new and existing characters and update talent points immediately; the open skills panel refreshes after XP packets.
- Connector and Forgified Fabric API now also run on the server.
- Export checks accept the pinned both-side talent mod and validate its Fabric dependencies on both client and server.
- Refreshed verified build metadata for the pinned Create Aeronautics: Throwable Rope Connector.

## 0.6.0

- Added Chalk for physical route marks and illuminated signs, including Nature’s Spirit powder and white chalk block recipes.
- Added Animal Husbandry care, inherited livestock traits and lineage, with Fowl Play appearance compatibility, trough automation and location searching disabled.
- Added AgriCraft ReReloaded food and decorative crop breeding, with native Farmer's Delight produce and Create harvesting; excluded resource plants.
- Added a preflight screen for current ship mass, balloon support, gas and inspectable fuel.
- Added thirteen ecological Sky Whales forms, with actual block textures, integrated eyes and habitat-dependent encounters, including lava lakes; distant whales have a departure grace period and survive ordinary chunk unloading. Physical carcasses supply meat and bones without overwriting existing blocks.
- Gave whale forms distinct bodies and habitats, with tail strokes, gliding and fin gestures; added commands to preview all thirteen forms without searching.
- Grounded the rooted whale's trees and resized its hollow log, removed overlapping granite geode surfaces, varied chalk erosion and vegetation, attached dripstone formations to the moving anatomy and added exposed lava. Restored native calls in whale previews.
- Gave every whale form a lighter belly and jaw with throat grooves, larger pectoral fins, broad tail flukes and patches of related blocks on the flanks.
- Removed flickering overlapping surfaces from all thirteen whale forms.
- Lined the granite whale's geode with amethyst and added fossil ribs to sandstone, flowering azalea to rooted and grey rain-cloud undersides to cloud whales.
- Whale calls now carry about 96 blocks, the same for natural whales and previews.
- Over open void, the island the player stands on now decides a whale's form; high islands keep their own forms instead of always producing snowy whales.
- Added Joy of Painting for player-painted canvases, glass pictures and easels, with a full-size held artist's palette.
- Hid Forgematica area-selection outlines by default.
- Unified cooking of physical raw eggs into Farmer's Delight fried eggs, retaining shared uses for previously cooked eggs.
- Corrected conflicting food-processing recipes, copied ingredients and fluid duplication through cream cheese and bottled drinks.
- Gave the item silo and package-list filter distinct crafting layouts at unchanged material costs.
- Added synchronized height-layer selection to both Xaero maps; native Xaero display is the default, with optional automatic following and manual controls.
- Added English and Russian captions for important spell, attack and impact sounds from Iron's Spells.
- Added a documentation page with diagrams of how the pack's systems connect, marking planned connections separately.
- Added a shared client switch for the pack's 3D held-item models, enabled by default; disabling it restores original models after a resource reload.
- The engineering stage brings together mechanical workshops, foundry processing, fuels, steam power, fluid delivery, controls and artillery.
- Restored missing RSGauges button and pressure-plate ingredients and observer block categories.
- Restored hay and rice bales as inputs for the automated horse-feed recipe.
- Added missing bucket grouping for 313 containers, restoring their use with Create tag filters.
- Extended held 3D models to all bucket families, steam canisters, the cannon worm and AgriCraft/Animal Husbandry equipment and Joy of Painting supplies; bucket contents retain animated liquids, food, steam, lighting and captured creatures. Redesigned the greenhouse monitor’s icon and held form.
- Added whale waters, regions of sky with twice the whale encounters at the same overall rate, rare pods of two or three whales, whales that briefly escort a ship, and swifts circling whales.
- Added whale falls: skeletons on islands and set into island undersides, with a modest share of whale bone.
- Added the Sky Photo Journal advancement tab for photographs of every whale form, airships and a sky village.
- Added Celestia for shooting stars, meteor showers and wishes, Auroras for an aurora without shaders and with MakeUp and Aeronautics Wind Sound for wind on a moving ship; Complementary's aurora now appears at full moon or in snowy regions.
- Awakened geysers give paragliders a short updraft.
- Fixed the Celestia advancement tab background.

### 0.5.4

- Added Steam Powered boilers, liquid steam storage and transfer, and three engine/flywheel tiers using brass, iron and foundry steel.
- Fixed full boiler output from weak positive external heat; pinned steam output, engine consumption and fuel conversion settings.
- Fixed spent steam returning after chunk reload, including engines drawing directly from a boiler across a chunk boundary.
- Made produced steam usable by native fluid orders and prevented canisters from losing steam when an engine lacks space for a full refill.
- Added Extra Gauges and its Deployer API for optional counters, conditions and factory control alongside RSGauges panels.
- Added FluidLogistics native fluid packages, packagers, unpackagers and order delivery for the pack's registered fluids.
- Restricted Infinite Fluid Tanks to water and lava, preserving finite oil and fuel supplies.
- Added brass-based Hand Pointer reforging using existing building-tool effects.

### 0.5.3

- Added Create: Diesel Generators with crop fuels, oil refining and compact, modular and huge engines.
- Added oil-bearing rock matching its host stone on island undersides and finite shared chunk reserves of 48–96 buckets, with scanner readings tied to the remaining oil. The rock can be mined without drops.
- Added explicit plant oil, ethanol, biodiesel, diesel and gasoline rules for Liquid Fuel; fixed container returns, partial transfers and paid heat accounting.
- Fixed fuel use for short sprayer bursts, turret shots, empty lighters and stopped modular engines.
- Added hammer, wire-cutter, sprayer and scanner reforging, plus balanced manual sheet-to-wire recipes.
- Added held 3D equipment models while preserving native states and lighter variants.
- Fixed the entity filter sample transfer.

### 0.5.2

- Added the mechanical workshop from Vintage Improvements — SSW Edition: bending, polishing, spring coiling, helve hammer, centrifuge, vibrating table and stationary processing laser.
- Added Create: Metallurgy with melting, alloying, graphite molds and casting, including steel, tungsten and obdurium production.
- Added shared steel sheets and compatible foundry steel and bronze tags; repaired rod-to-wire recycling loops for steel, zinc, netherite and bronze.
- Removed the diamond-to-emerald joke and the cobblestone-to-gravel lathe test recipe; repaired sulfur and vanadium crushing routes.
- Added steel-based ladle reforging that reduces manual-opening burn risk while preserving fluid capacity and contents.
- Fixed a server crash when opening a filled ladle to pour fluid.
- Extended Island Atlas styling to the lathe, recipe-card and ladle-filter screens.
- Restored glass inputs for crafting the stationary laser and cutting clear and stained glass.
- Fixed EMI recipe lookup for all six ladle styles, including filled and reforged ladles.

### 0.5.1

- Added RSGauges Unofficial Fix for redstone gauges, switches, timers and sensors.
- Create: Liquid Fuel allows lava to be pumped into Create’s Blaze Burners.
- Create Big Cannons adds artillery that players can build and operate. Projectiles can temporarily load nearby chunks during flight.
- Added Create: Connected for compact transmissions, kinetic energy storage and more flexible fluid and item handling.
- Gave the armor inspection tool, gas mask and Switch Link Pearl 3D models in hand.
- Added reforging for the ram rod, worm, cannon welder, armor inspection tool, gas mask and Switch Link Pearl. EMI shows materials, odds and effects.
- Extended Island Atlas artwork to artillery controls, the gas-mask overlay, redstone configuration and the sequenced pulse generator.

## 0.5.0

- CI rejects releases that skip a published stable major version.
- Farmer’s Delight knives, the Wetland Whimsy dagger and the ice sickle have a short first-person slash. The skillet uses a heavy strike.
- Hid Spyglass Astronomy stars, planets and constellation lines behind Distant Horizons terrain when shaders are active.
- Gave higher-quality grappling hooks more reach, less wear and lower hunger exhaustion when throwing, climbing and jumping off.
- Moved the anvil’s rename formatting guide beside the name field.
- Added Island Atlas artwork for the main menu, loading screens, menus, inventories, workstations, reforging and the EMI recipe viewer. Extended the palette to modded container panels and controls.
- Moved the nutrition button clear of the inventory sorting controls.
- Updated the CI actions and the Java, Python, Go, and documentation toolchains.

### 0.4.6

- Added Theurgy alchemy, including resource separation, recombination and transmutation. The Hermetica guides players through the apparatus and recipes.
- Gave The Hermetica, divination rods and the Mercurial Wand 3D models in hand. Divination crystals retain their search and distance feedback.
- Added reforging for divination rods and the Mercurial Wand, with their materials and possible results in EMI.

### 0.4.5

- Added reforge variants for hand tools, fishing rods, weapons and shields. Existing variants remain available.
- Extended reforging to the autoloader crossbow and other weapons, armor, spellcasting gear, travel equipment, and field tools. Reforging preserves built-in spells, ammunition and stored contents.
- Fixed the duplicate first-person rope launcher while retaining Punchy's hand animation. The legendary reforge marks the estimated impact while crouching.
- EMI explains how to obtain, fill and turn in the Galosphere mining pouch.
- EMI shows the possible results for each item by grade, with grade chances, effect tooltips and a distinct Reforging icon.
- Necromancers killed by a player have a 1% chance to drop Misery.
- Fixed an intermittent startup crash when Distant Horizons initializes alongside Better Clouds.

### 0.4.4

- Added held 3D models for canteens, pouches, buckets, tankards, bottles and 31 Iron’s Spells weapons, books and other items. Kept the original inventory icons and item states.
- Gave the built-in spells on Amethyst Rapier, Boreal Blade and Spellbreaker a clearer hand motion. Added a brief first-person Echoing Strikes effect and kept the third-person drinking motion for Netherward Tincture.
- Wrapped Twilight Gale’s shaft in a softly glowing purple vine, used Allurite colors on Spellbreaker’s blade and added a faint glow to the Hither Thither Wand’s gem. The Bone and Decrepit Keys are held with their teeth and heads in view.

### 0.4.3

- Added epic equipment with two or three bonuses. Legendary gear combines comparable bonuses with a special effect. The quality roll precedes the variant roll, so adding variants preserves the grade’s odds.
- Expanded reforging to shields, tridents, maces, magical gear, fishing rods, knives, shears, slingshots, paragliders and underwater gear. Added new profiles for bows, crossbows, armor, work tools and grappling hooks.
- Added abilities such as 3×3 mining and tilling, an extra natural-block drop, charged melee finishers and mana recovery from spell kills.
- The Reforging category in EMI shows the gear, base material and lapis lazuli.

### 0.4.2

- Added four ordinary equipment ranks with distinct exceptional results for swords and tools. A legendary Frost Strike sword can be found in selected chests or obtained by rolling its rank at an anvil. [Hero’s Tiered](https://modrinth.com/mod/heros-tiered/version/GY1XViBt), [Hero’s Lib](https://modrinth.com/mod/heros-lib/version/QtGWytnQ).
- Reforging undamaged gear on the anvil costs one base material and one lapis lazuli. Each attempt replaces the full rank and keeps enchantments. Switching back restores the anvil’s stored repair inputs.
- Added ranks to all five [grappling hooks](https://modrinth.com/mod/yori3os-grappling-hooks/version/lf4DqQBf). Their ranks affect ascent and descent speed.
- Updated [EMI](https://modrinth.com/mod/emi/version/5sIPA1To) to resolve the client startup conflict with [Hero’s Lib](https://modrinth.com/mod/heros-lib/version/QtGWytnQ).

### 0.4.1

- Added [Iron’s Spells ’n Spellbooks](https://modrinth.com/mod/irons-spells-n-spellbooks/version/slKLosTb) with [Iron’s Lib](https://modrinth.com/mod/irons-lib/version/sQyzhxuH), [Curios](https://modrinth.com/mod/curios/version/yohfFbgD) and [Player Animator](https://modrinth.com/mod/playeranimator/version/HJZB6bmA). Village chests contain level-one Magic Missile and Healing Circle scrolls that can be inscribed in a copper spell book.
- Adapted magical structures in the Overworld to island terrain. Teleport is limited to level one with a 20-second book cooldown. Recall requires a spell book. Portal and Angel Wings are disabled.
- Tapping the middle mouse button casts a spell, and holding it opens spell selection. Creative picking is unchanged. Ctrl with the middle button picks blocks in Survival.

## 0.4.0

- Completed the island exploration stage, with its selected nature, discoveries and expedition preparation content delivered in earlier updates.

### 0.3.7

- [Spyglass Astronomy for NeoForge](https://www.curseforge.com/minecraft/mc-mods/spyglass-astronomy-neoforge/files/8338853) adds the ability to observe planets and draw and name constellations through a spyglass.
- Added the clovers, mooblooms, honey foods and honeycomb blocks of [Buzzier Bees](https://modrinth.com/mod/buzzier-bees/version/Y12rtT96), keeping ordinary cows in sunflower plains.
- Added water trails and splashes from swimming, rowing and moving floating structures with [Wakes Reforged](https://modrinth.com/mod/wakes-reforged/version/Z3Ic8n5N).

### 0.3.6

- Reworked held equipment models for aquatic and building tools, workshop supplies, rope fittings, kitchen knives and cave equipment. Coral heads sit in their mounts, and fan-shaped and spiral shells have distinct shapes. Refined boomerangs, bombs and handheld instruments. Excavation brushes share a shape with tier-specific grips and ferrules. Casting nets have weighted hems and a pouch visible in first person. The crab claw has distinct empty and charged forms. Restored full paint-brush coloring, missing held-model textures and flat inventory icons. Sandpaper retains its polishing effect. Refined the held models of navigation instruments and field equipment, including a hollow copper horn and a clearer projector lens. The lunchbox is held upright from below in first person.

### 0.3.5

- Fixed ore-page text overlap and geode slot backgrounds. Restored generated leaf-pile textures and steel wool in creative search.
- Gave the ice sickle a solid angular blade, rectangular shaft and blocklike socket matching the existing 3D tools. Mouse-wheel input reaches the inventory at tooltip scroll limits.
- Added steel-wool crafting from four iron nuggets in the inventory or at a crafting table.
- Added [EMI Ores](https://modrinth.com/mod/emi-ores) with active island-generation data, lower ores, blackstone variants and geode selector frequencies.
- Added [Immersive Weathering: Renewed](https://modrinth.com/mod/immersive-weather-renewed) for changing building materials. Restored iron waxing, safe unwaxing, entity drops and flower-crown textures in the port.
- Added [LittleTiles](https://modrinth.com/mod/littletiles) for detailed construction, custom furniture and animated doors, retaining tile material mass on [Sable](https://modrinth.com/mod/sable) moving structures.
- Added biome arrival names through [Traveler's Titles](https://modrinth.com/mod/travelers-titles), including lower islands. Hid the open-sky biome between islands.
- Removed the airborne mining-speed penalty while attached to [Yori3o's Grappling Hooks](https://modrinth.com/mod/yori3os-grappling-hooks).

### 0.3.4

- Replaced the square sun and moon with a round golden Sun and a cool blue cratered Moon, retaining all eight lunar phases.
- Blocked backup publication and rotation after world-save errors, including errors swallowed by native storage. Snapshots wait for pending point-of-interest writes.
- Included the owned resource packs and backup configuration needed to run the documented checks from the distributed source archive.
- Added pages for long status-effect descriptions in [EMIffect](https://modrinth.com/mod/emiffect), retaining access to their ingredients.
- Removed the [OpenCL](https://modrinth.com/mod/c2me-ocl) chunk-generation module. Retained parallel CPU generation through [C2ME](https://modrinth.com/mod/COlSi5iR).
- Restored native singleplayer terrain delivery so ready chunks are not held behind an unavailable nearest chunk by the pack's network-style quota.
- Creative inventory search starts preparing before the screen opens and responds to queries while the index builds.
- Restored cave starts in thinner usable island bodies while protecting their undersides and fluid basins.
- Reworked equipment models around their original icons, with separate grips, thin working edges, hollow nets and coils, tier-specific fishing rods and native active states.
- Retained native inventory icons while using custom equipment models only in hands. Preserved the compass icon on the creative Search tab.
- Corrected the aquatic creature net's held orientation in both hands and perspectives.
- Restored the overhead grappling pose after player animations, including creative hovering, while preserving ordinary item actions.
- Attached the third-person grappling chain to the rendered handle, including animated arms and ship transforms.
- Reduced grappling-chain link size, brightened its metal texture and corrected its lighting normals.
- Gave held clocks and compasses bevelled metal cases, inset faces and moving celestial markers or raised needles. Rebuilt the goat horn as one curved hollow shell and the lead as separate faceted rope turns.
- Aligned aquatic hoe heads, turned instrument faces and workshop working ends toward their intended directions, and restored flat inventory icons for grappling-hook components.
- Rebuilt the celestial bow with bending limbs, nets with mesh pouches, and the trowel with a pointed blade. Corrected wooden abacus materials and the metal surfaces of returning mining tools.
- Simplified net weave and rebuilt utility equipment around its original materials and working parts. Removed protruding rim pieces and competing brush surfaces, and retained readable hand orientation through every instrument state.
- Matched the modded compasses and copper horn to their existing shape families, preserving their native targeting and use states. Raised the rope connector in both hands.
- Disabled the grappling hook from [Critters and Companions](https://modrinth.com/mod/critters-and-companions), retaining its animals and other equipment.

### 0.3.3

- Fixed the rider animation on elephants from [Naturalist](https://modrinth.com/mod/naturalist).
- Illager manors from [Dungeons and Taverns](https://modrinth.com/datapack/dungeons-and-taverns) now check ground beneath their wings and no longer extend unsupported foundations far into the void.
- Added [Naturalist](https://modrinth.com/mod/naturalist) and [Critters and Companions](https://modrinth.com/mod/critters-and-companions) wildlife, taming, cargo animals and useful small companions. Disabled bird head-perching and parrot ascent, and fixed extra food consumption when feeding otters.
- Added [Wetland Whimsy](https://modrinth.com/mod/wetland-whimsy)'s swamp habitat, ruins, suspicious-mud archaeology, coins, pots and incense encounters. Preserved complete swamp dungeons with supported entrances and room floors.
- Added [Better Archeology](https://www.curseforge.com/minecraft/mc-mods/better-archeology)'s excavation sites, fossil reconstruction, archeology table and artifact rewards, adapting structure support to the islands.
- Protected fossil-bearing dirt and its finds from ordinary grass and moss replacement during world decoration.
- Added the four intact static merchant and pillager balloons and dirigibles from [Creat Aeronautics Structures](https://modrinth.com/mod/creat-aeronautics-structures/version/aMCksPon).
- Added rare complete settlements from [Sky Villages](https://www.curseforge.com/minecraft/mc-mods/sky-villages-forge) in the upper sky, keeping their assembly below the world ceiling.
- Updated NeoForge to 21.1.244.
- Assigned the previous bird and coastal foods to their nutrition groups, including crab boil servings.
- Long structure searches in server checks now span multiple ticks.

### 0.3.2

- Reduced the new-world creation pause by reusing native terrain checks during [Spawn](https://modrinth.com/mod/spawn-mod)'s dodo-island search, retaining its placement and support criteria.
- Fixed dodo-island site selection accepting unsuitable locations where the island could not generate.
- Fixed crashes in food tooltips, meal effects and serving shared dishes caused by [Spawn](https://modrinth.com/mod/spawn-mod)'s compatibility with the installed [Farmer's Delight](https://modrinth.com/mod/farmers-delight).
- Updated NeoForge to 21.1.234.
- Added [Fowl Play](https://modrinth.com/mod/fowlplay) and [Hybrid Birds](https://modrinth.com/mod/hybrid-birds), with habitats and ground/flight checks adapted to exposed island layers.
- Added [Spawn](https://modrinth.com/mod/spawn-mod)'s wildlife, ant gardens, marine habitats and small island ecosystems, using physical basin waterlines and seabeds.
- Added [This Rocks!](https://modrinth.com/mod/this-rocks-forge)'s collectible ground and underwater details on island surfaces.
- Added [Explorify](https://www.curseforge.com/minecraft/mc-mods/explorify)'s camps, buildings and ruins, with complete-assembly support and projected-path checks.

### 0.3.1

- Replaced the repeating square marine-biome pattern with seeded irregular habitats. Existing generated chunks retain their stored biomes.
- Gave fishing rods distinct three-dimensional models matching their inventory sprites, with volumetric reels and no hanging tackle after casting. Added volumetric grappling hooks and lunch box models.
- Adapted glider hand poses to the installed animation stack.
- Kept ordinary sprinting and swimming available when glider stamina is depleted.
- Rope controls now use Shift/Ctrl. The former default pair migrates once, and the chain attaches to the animated handle.
- Preserved original mod titles in Russian menus and added English/Russian Stamina Efficiency descriptions for [EMIffect](https://modrinth.com/mod/emiffect).
- Increased the nutrition deficit penalty to four attack-damage points, wrapped nutrient hints, and explained attachment and statue trades in item hints and guides.
- Added [Hybrid Aquatic](https://modrinth.com/mod/hybrid-aquatic) for marine habitats, wildlife, diving equipment and underwater encounters, with [Tide](https://www.curseforge.com/minecraft/mc-mods/tide) for fishing equipment and the fishing journal.
- Added [Paragliders](https://www.curseforge.com/minecraft/mc-mods/paragliders) with its stamina and statue progression, and [Yori3o’s Grappling Hooks](https://modrinth.com/mod/yori3os-grappling-hooks) for rope movement and hanging while mining.
- Added drinking water, purification and moderate temperature through [Legendary Survival Overhaul](https://www.curseforge.com/minecraft/mc-mods/legendary-survival-overhaul), preserving ordinary hunger and health regeneration without limb injuries.
- Added food groups through [Nutritional Balance](https://www.curseforge.com/minecraft/mc-mods/nutritional-balance), with a deficit penalty and a redesigned nutrition display.
- Added English and Russian names, help and configuration text for the new systems.
- Adapted marine habitats, seabed structures and fishing depth to island basins. Retained native aquatic hook rewards and floating crates through the unified fishing system.
- Required natural support for standalone Overworld statues and corrected rotated underground statue bounds before placement.

## 0.3.0

- Completed the selected QoL mod set introduced in the preceding updates.
- Restored branching cave passages and chambers inside island layers, including basalt and chalk terrain. Placed granite and diorite below the actual island surface.
- Greatly reduced the density of the small-island grid, varied island sizes and positions, and gave selected small and medium islands a single biome.
- Added broad low-altitude volcanic islands with enclosed lava basins, blackstone, deepslate, magma, cooled basalt patches and basalt columns.
- Rejected shipwrecks hanging between island layers and required natural support beneath the badlands miner outpost's main platform.
- Prevented a recursive origin-chunk load during [Sable](https://modrinth.com/mod/sable) physics classification with [Supplementaries](https://modrinth.com/mod/supplementaries), which could stall server progress and commands.
- Held maps render while their data arrives. Both map-holding arms rise in [Punchy](https://modrinth.com/mod/punchy-fpa).
- World generation changes apply to new chunks. Existing islands retain their terrain, with possible seams along explored boundaries.

### 0.2.6

- Added the Waystone Sigil to the waystone creative tab and Minecraft's creative search.
- Added exact waystone XP prices and level-progress balances to the display, replaced the activation sigil artwork and extended its 25% loot roll to selected modded exploration containers.
- Removed crafting and catalog entries for three disabled travel items. Existing epitaphs can no longer be spent for an unavailable death-return route.
- Added [HT's TreeChop](https://www.curseforge.com/minecraft/mc-mods/treechop) and [Panda's Falling Trees](https://www.curseforge.com/minecraft/mc-mods/pandas-falling-trees) for progressive chopping and falling trees, with approximately 1.5 nominal axe durability per harvested log.
- Added grounded dropped items and deliberate right-click/crouch collection with [ItemPhysic Full](https://modrinth.com/mod/itemphysic), retaining automatic pickup for common resources.
- Added [Waystones](https://modrinth.com/mod/waystones) and [Waystones: Sable](https://modrinth.com/mod/waystones-sable) with loot-only activation sigils, paid stone-to-stone travel and support for ship destinations. Portable teleports are disabled.
- Added English and Russian interface, configuration and help text for the new conveniences.

### 0.2.5

- Disabled the [Better Clouds](https://modrinth.com/mod/better-clouds) warning about Minecraft clouds being turned off by default.
- Added [Crafting Tweaks](https://modrinth.com/mod/crafting-tweaks), including support for the crafting terminal from [Tom’s Simple Storage](https://modrinth.com/mod/toms-storage).
- Added clipboard material imports into [EMI](https://modrinth.com/mod/emi) with [EMI: Create Schematics](https://modrinth.com/mod/emi-create-schematics).
- Added schematic projections, material lists and verification with [Forgematica](https://modrinth.com/mod/forgematica), using Right Alt shortcuts and ordinary placement reach.
- Added [InvMove](https://modrinth.com/mod/invmove) with search-focus and tutorial-input compatibility, plus English and Russian interface and configuration text for the new conveniences.
- Added [JEI](https://modrinth.com/mod/jei) recipe providers through the existing [EMI](https://modrinth.com/mod/emi) interface, plus loot conditions and functions from [Advanced Loot Info](https://modrinth.com/mod/advanced-loot-info).
- Added persistent workstation contents with [Easy Anvils](https://modrinth.com/mod/easy-anvils) and [Easy Magic](https://modrinth.com/mod/easy-magic). Added free names, fully priced anvil work above 40 levels, and manual enchanting rerolls for one lapis and five experience points.
- Added [Horseman](https://modrinth.com/mod/horseman) with movement, taming, cargo and recall conveniences, retaining the existing mount HUD.
- Added [Accurate Block Placement Reborn](https://modrinth.com/mod/accurate-block-placement-reborn) through the existing bridge for continuous block rows with ordinary reach and material consumption. Fast breaking is disabled.
- Added [Nature’s Compass](https://modrinth.com/mod/natures-compass) and [Explorer’s Compass](https://modrinth.com/mod/explorers-compass). Searches are free to 5,000 blocks. Only a successful farther result within 10,000 blocks costs one experience level.
- Added hourly active-play world backups with [Simple Backups](https://modrinth.com/mod/simple-backups), quiet routine operation, five copies per world and a shared soft 2 GiB storage budget.

### 0.2.4

- Added [Distant Horizons](https://modrinth.com/mod/distanthorizons) for distant islands, with a 64-chunk radius, Russian settings and support for both supplied shaderpacks. Spyglass zoom shows the distant view in more detail.
- Optimized island terrain generation.
- Fixed startup when OpenCL acceleration is disabled in the generation configuration.

### 0.2.3

- Added [Better Advancements](https://modrinth.com/mod/better-advancements), [Advancement Plaques](https://modrinth.com/mod/advancement-plaques) and [Pick Up Notifier](https://modrinth.com/mod/pick-up-notifier) for advancement browsing, notifications and pickup information.
- Added [Boat Item View](https://modrinth.com/mod/boat-item-view), [Trade Cycling](https://modrinth.com/mod/trade-cycling), [Dismount Entity](https://modrinth.com/mod/dismount-entity) and [Clumps](https://modrinth.com/mod/clumps) for boating, trading, dismounting mobs and collecting experience.
- Added villager and wandering trader information through [EMI Trades Reborn](https://modrinth.com/mod/emi-trades-reborn).
- Supplied missing English and Russian settings, advancement criteria and trade information for the new conveniences.
- Included [Clumps](https://modrinth.com/mod/clumps) in client installations so experience merging also works in singleplayer.
- Used a liquid interaction sound for milk buckets instead of the cow voice assigned by [Sounds](https://modrinth.com/mod/sound).

### 0.2.2

- Disabled item model previews in the starting [Legendary Tooltips](https://modrinth.com/mod/legendary-tooltips) configuration to prevent overlap with [Quark](https://modrinth.com/mod/quark)'s attribute icons.
- Fixed a crash when opening settings sections for [Equipment Compare](https://modrinth.com/mod/equipment-compare) and [Legendary Tooltips](https://modrinth.com/mod/legendary-tooltips).
- Checked the full ground footprint of Ocean Fortress from [Philips Ruins](https://modrinth.com/mod/KdJhOYVV) and the rock cover above Pink Salt Shrine from [Galosphere](https://modrinth.com/mod/Kn7xyQ1v), rejecting unsuitable island edges.
- Added [Jade Addons](https://modrinth.com/mod/jade-addons-forge), [EMI Enchanting](https://modrinth.com/mod/emi-enchanting), [EMIffect](https://modrinth.com/mod/emiffect) and [Enchantment Descriptions](https://modrinth.com/mod/enchantment-descriptions) for machine, enchantment and effect information.
- Added [Smart Tooltip Scroll](https://modrinth.com/mod/smart-tooltip-scroll), [Equipment Compare](https://modrinth.com/mod/equipment-compare) and [Legendary Tooltips](https://modrinth.com/mod/legendary-tooltips), with English/Russian settings and a native editor for the latter two.
- Filled missing enchantment and effect descriptions in English and Russian while preserving the warning names of internal enchantments.

### 0.2.1

- Fitted the underground rooms of Creeping Crypt from [Dungeons and Taverns](https://modrinth.com/datapack/dungeons-and-taverns) inside suitable islands while preserving its surface entrance.
- Aligned held lantern and soul lantern handles with [Punchy](https://modrinth.com/mod/punchy-fpa)'s first-person grip when using [Extended Illumina NEA](https://modrinth.com/resourcepack/extended-illumina-not-enough-animations).
- Restricted rain-impact particles to rainy biomes while retaining [Particle Rain](https://modrinth.com/mod/particle-rain)'s weather sounds.
- Used blackstone variants for the eight vanilla ores, [Create](https://modrinth.com/mod/create) zinc and [Galosphere](https://modrinth.com/mod/galosphere) palladium when deposits form in blackstone terrain.
- Filled missing English and Russian content, description and interface translations, including generated storage wood names. Corrected lost formatting arguments and made [Saplanting](https://modrinth.com/mod/saplanting)'s Russian command language selectable.
- Added client-only [BetterF3](https://modrinth.com/mod/betterf3), [Cherished Worlds](https://modrinth.com/mod/cherished-worlds) and [Leave My Bars Alone](https://modrinth.com/mod/leave-my-bars-alone).
- Tracked authored ore-tag extensions separately from adopted generator data during pack validation.

## 0.2.0

- Completed the selected audiovisual atmosphere stage developed through the preceding 0.1.x releases.
- Assigned empty space away from islands to an empty biome with a small terrain buffer.
- Kept rain and thunderstorm weather enabled in the air between islands.
- Checked terrain only for matching climate candidates during native three-dimensional biome searches.
- Restored [Quark](https://quarkmod.net/)'s cave biome selection through the island biome source.
- Preserved native stronghold rings and underground structure eligibility when separating island biomes from empty sky.
- Preserved bees placed from structure templates during background generation by isolating their AI constructor's random access.
- Restored buried treasure chests on basalt beaches in newly generated chunks after the usual rock search finds no site.
- Filled missing English and Russian biome names and selected item, entity, effect and interface translations.
- Added dedicated-server coverage for Overworld, Nether and End biomes, natural feature and structure block writes, and native placement filters and weighted selection, plus teleport chunk-delivery diagnostics.

### 0.1.7

- Added biome color variation, campfire smoke, decorative birds, eating animations and selected interaction and hit particles.

### 0.1.6

- Added three small decorative planets, brighter accent stars and a fixed northern guide star, fading with daylight, weather and the horizon.
- Enabled **Hear yourself** in the initial [Sound Physics Remastered](https://modrinth.com/mod/sound-physics-remastered) profile.
- Pinned Forgified Fabric API to a build whose bundled modules support the current NeoForge. Rejected incompatible bundled NeoForge requirements before export.
- Added client-side Puddles & Floods with Forgified Fabric API, disabling floods, raised water and drip puddles. Disabled Complementary water-height waves to keep puddles above the ground.
- Added distance-dependent lightning strike sounds with ImmersiveThunder, retaining Sounds footsteps and interaction audio.
- Gave the vanilla/MakeUp star field a wider size range and increased Complementary star density.
- Pinned official CurseForge files by project/file ID and verified their unchanged client override exports.

### 0.1.5

- Added Fresh Animations: Quivers for skeletons, strays and bogged, retaining their current Fresh Animations models and movement through a client compatibility adapter.

### 0.1.4

- Added standalone Punchy with restrained initial hand/camera settings and an adapter for the current EMF hand-render state. Retained Fresh Animations, FA Player and Not Enough Animations.
- Added Refined Tools with native Modefite and Puzzle, bundled MidnightLib and independent missing-parent model shims.
- Added Particle Rain with a precipitation-only Sable movement opt-out, dimension-aware height bounds and corrected altitude-independent wind.
- Kept material rain audio with Cool Rain and rain impacts with Subtle Effects, disabling duplicate Particle Rain ripples and splatter.
- Prevented Puzzle from replacing the logo texture already retained by the NeoForge loading screen.
- Rendered held Refined tridents through their block model and separated the Refined compatibility resourcepack.
- Restored Punchy rod-tip capture in both Flerovium fast item renderers, including its shader path.
- Replaced the weather platform with a ready-made Aeronautics airship by Tommobean, created by one cheat command with a fueled engine, native levers and steering wheel. Preserved editing, save/reload, return and removal.
- The pilot is seated only after the client loads the test airship.

### 0.1.3

- Added material-dependent rain sounds and craftable wind chimes with native Sable support.
- Added an Otherworld-style shoulder camera and guarded redundant zero-sway rotation on Sable ships.
- Added restrained vanilla sky colors and smaller stars through Polytone and the atmosphere resourcepack.
- Added Fusion Connected Blocks, Fusion Block Transitions and Create Style Sophisticated Backpacks as initial resourcepack selections.
- Added Beautiful Enchanted Books for distinct enchanted-book appearances.
- Added Better Clouds and routed the prepared shader profiles through vanilla clouds.
- Added Sound Physics Remastered for reverberation and sound occlusion.
- Added Exposure photography and Immersive Melodies instruments.
- Added Visual Workbench with persistent crafting-table contents and updated Puzzles Lib for it.
- Allowed the exact owner-approved Sound Physics Remastered beta file while retaining checks against unapproved prereleases.
- Guarded Dramatic Doors conversions that reference door variants absent from Chipped.

### 0.1.2

- Added Handcrafted furniture and Chipped building variants with Resourceful Lib and Athena.
- Replaced Cubic Leaves with Motschen’s Better Leaves.
- Removed First-person Model after body clipping and downward-view obstruction during flight. Retained the player animation packs.
- Added Polymorph for choosing between matching crafting results, including EMI recipe transfer.
- Added Fusion Connected Glass with Fusion, Falling Leaves, Fresh Animations: Player Extension, and portable light through LambDynamicLights and Extended Illumina NEA.
- Selected the new resourcepacks in fresh client profiles and kept flowering azalea particles with Subtle Effects to avoid duplicate ambient falling leaves.

### 0.1.1

- Added the author's manifesto on AI and authorship, discussing Modrinth's rules in English and Russian.
- Grouped Character and combat, Magic and Settlements in the sidebar, each with an Overview page.
- Applied the Night Sky and Gold website palette in light and dark modes.
- Used the selected Mysterious Islands title cover on the documentation homepages.
- Added real pack screenshots to the README, homepage, gallery and world guides, with lightweight web images and English/Russian captions.
- Fixed the Inventory Profiles Next settings section so refill indicators are hidden without disabling sorting or refill.
- Added Fresh Animations with EMF/ETF, Cubic Leaves and Create Touch-Ups, enabled for new client profiles.
- Validated selected resourcepack files against the pack inputs and showed resourcepacks in the dependency table.
- Kept accumulated changes under one version until publication and defined numbered stage, core-content and integration milestones.
- Rendered download links from neutral installation instructions without rewriting changelog headings.
- Checked pack versions in integration titles and both changelogs before retaining release exports. Exempted updates with unchanged pack content.
- Built release notes from the current version's section in the checked source snapshot.
- Added a dedicated release guide and grouped release navigation separately from compatibility and support.

## 0.1.0

### Build and publication

- Verified pack exports for pull requests and branch pushes, and added pinned GitHub Actions validation.
- Added opt-in GitHub releases, Modrinth uploads and documentation deployment with persistent publication progress and scheduled recovery.
- Added a separate CurseForge export preflight and reviewed file mapping. Kept the channel disabled.
- Added an English Modrinth project profile linking to English and Russian documentation, a credited icon candidate and opt-in synchronization of page text and icon.

### Foundation and compatibility

- Bundled the unchanged client-only Flywheel 1.0.6 artifact with its MIT notice instead of leaving a Maven URL in the exported download list.
- Included complete corresponding source and build instructions beside the GPL-licensed owned mod.
- Replaced distributed modified CTOV, Dungeons and Taverns, Philips Ruins, Galosphere and ancient-city resources with local loading transformations. Removed the unused legacy end-city ship template.
- Added a repeatable server smoke check for ship progression and assembly.
- Default Minecraft sound sliders are set to 15%.
- Added ScalableLux with a vanilla-lighting adapter for Sable ships and repaired Create auxiliary light on them.
- Added opt-in client commands for showing the local test monitor and recording a chosen duration without game keybindings.
- Installed the pinned Corretto archive directly in CI so Java 25 setup accepts the exact build.
- Added an opt-in, bounded trace for Sable sublevel tracking and movement events.
- Updated Item Descriptions to its NeoForge build to avoid loading the Fabric Jade plugin.
- Added the missing AmbientSounds suspense category for pale-garden ambience.
- Removed a source of decoration-placement differences caused by C2ME lighting neighbouring chunks prematurely.
- Prepared native feature indexes while opening a world despite TerraBlender cancelling the usual validation call, and paced singleplayer terrain batches using client feedback.
- Pinned Flywheel 1.0.6 explicitly so Vanillin's older bundled copy cannot block startup with Sable and Simulated.
- Added ImmediatelyFast, More Culling, Flerovium, BadOptimizations and block-entity-only Vanillin with conservative defaults. Replaced Iris/Flywheel Compat with Colorwheel.
- Added Structure Layout Optimizer with Resourceful Config. Kept layout-changing template deduplication disabled.
- Added C2ME and OpenCL generation with an owned island, basin and city-cavern adapter. Moved the pack runtime to Java 25.
- Kept chunk generation on the CPU until GPU programs are ready, including after a compilation failure, so waiting for the GPU cannot block saving and shutdown.
- Compiled island density calculations and reused basin geometry and density bounds while preserving interpolation and biome sampling order.
- Reused island-column geometry within each aquifer to reduce repeated calculations during chunk generation.
- Marked the bundled default options as Minecraft 1.21.1 data to avoid legacy keybinding conversion when loading fresh settings.
- Established the pinned Minecraft 1.21.1 / NeoForge 21.1.230 foundation with Create, Aeronautics and the owned island generator based on Aero Islands.
- Updated Sable, Sodium, Aeronautics, Iris and their related compatibility mods together. Resolved Sable’s dedicated-side client-class errors and filtered Gyro’s invalid placeholder physics entry.
- Updated Supplementaries to 3.6.8 and Moonlight to 3.0.18 to address the Sodium fluid-renderer crash.
- Repaired incompatible recipes, mushroom tags, advancements and datapack entries.
- Removed the duplicate ModernFix biome-temperature patch, overlapping Quark inventory features, Prickle, Structurify and the redundant Terralith spire override.
- Disabled Quark hotbar swapping and hid Inventory Profiles Next AutoRefill indicators while retaining refill.

### World generation and structures

- Reduced added small and exceptionally large island selection by about 15%, retaining surviving layout sizes and positions.
- Corrected trial chambers appearing almost entirely above ground by choosing sites where most exterior roofs are covered by rock.
- Removed erroneous badlands spires built through the void down to the world floor while retaining spires on land. Limited long basalt bridges between islands with large height gaps.
- Reworked the smooth geometric forms of added islands and mountains with varied elevations, ridges, cavities, ledges and irregular chasms, and gave ocean basins uneven seabeds.
- Removed solid terrain filling around underground rooms that blocked passages.
- Gave ancient cities shared caverns with uneven ceilings and rejected sites that would cut through an ocean basin floor.
- Added support checks for Dungeons and Taverns combat shrines and submerged conduit ruins. Witch Villa recognizes the installed mods’ swamp biomes.
- Extended the Overworld to Y−128…383, added lower and small islands, and introduced rare broad islands with mountain relief.
- Replaced void in some ocean regions with deep island basins and matching ocean and shore biomes. Monuments select suitable sites on their seabeds.
- Adapted icebergs, blue ice and aquatic spawning to local basin water levels.
- Preserved existing effective ore heights and added separate lower placements.
- Replaced the external Aero Islands mod with owned generation using Lithostitched. Retained its natural island density and existing integrations, substituted vanilla biomes/materials, and excluded Aero’s custom content.
- World generation selects a naturally supported starting island with the required size and spawn height.
- Prevented Nature’s Spirit pillars from reaching the world floor and aquifers from creating unsupported stone spheres in the void.
- Restored Terralith biome selection, surface materials, village entries and seasonal tower eligibility.
- Fixed affected Minecraft, Philips Ruins, Dungeons and Taverns and Terralith complexes hanging beyond island edges by checking the whole assembly and rejecting unsuitable sites.
- Restored stronghold floors. Preserved the original rooms and rewards of strongholds and ancient cities.
- Repaired template references, obsolete blocks and items, Allay listener data and hanging-entity anchors. Removed the dangling Philips Ruins `ancient_dungeon_6` pool entry.
- Extended amethyst geode placement into high islands.
- Corrected Nature’s Spirit’s transition between rock layers to Y−8…25 in new chunks.
- Restored natural Small End Islands and their native feature by correcting TerraBlender’s island-biome input. Pinned its standard edge and island region sizes.
- Reused native noise volumes for structure terrain checks.
- Used Minecraft’s standard data conversion when loading 830 original Dungeons and Taverns templates, preserving loaded data and authored layouts.

### Structure searches and maps

- Continued direct player structure searches across server ticks and cancelled replaced or disconnected searches.
- Structure searches yield between ticks while waiting for structure-start chunks and release each owned search ticket on completion, failure or cancellation.
- Avoided creating and syncing empty region files during native structure scans while preserving cartographer trades, targets and maps.

### Development tools and documentation

- Separated repository checks from local development-assistant tooling and documented standalone development commands and dependency provenance.
- Prepared automated GitHub Releases, documentation deployment and optional Modrinth publication after main-branch verification.
- Reported a content fingerprint for verified modpack exports independently of ZIP timestamps.
- Supported exact, audited Maven downloads alongside Modrinth dependency pins.
- Refactored island feature generation into explicit shape, material and vegetation stages while preserving behavior.
- Strengthened compatibility and owned-JAR audits to reject invalid versions, missing metadata, duplicate and unreadable entries.
- Added typed pack tooling, verified downloads, strict server smoke checks and shared Python/Java validation.
- Rejected conflicting archive destinations and improved smoke-process cleanup and error detection.
- Added map-persistence and transition-height regressions and platform, artifact and result-hash checks for local template conversion.
- Added a bilingual documentation site with nested gameplay sections, a pack inventory and link checks.
- Separated agent context from public pages and added editorial rules and a compatibility procedure for new content.
