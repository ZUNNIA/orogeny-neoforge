# Changelog

## 1.1.2-neoforge.1

NeoForge port based on Orogeny upstream `master` at `ee157c92` (after the 1.1.2 release changes listed below).

### NeoForge
- Ported the mod from Fabric to NeoForge `26.4.0.34-beta` for Minecraft 26.4 and Java 25. Mod ID, registry IDs, datapack paths, commands, config file and model directory are unchanged.
- Replaced Fabric API entrypoints, events, biome modifications and config/game directory lookups with NeoForge equivalents. Biome source, density functions, placement modifiers and the tree decorator register through `DeferredRegister`; axolotl and inland-fish spawns and mountain ores are applied through NeoForge biome modifier JSON files and codecs.
- Removed the Fabric-only server spawn mixin. Spawn selection now runs on NeoForge's `LevelEvent.CreateSpawnPosition` and only for Orogeny worlds; other world types keep their vanilla spawn.
- The AI models are downloaded and loaded when an Orogeny overworld loads on the logical server, instead of during mod construction for every game launch.
- Embedded ONNX Runtime through NeoForge Jar-in-Jar for the windows (DirectML), cuda and cpu builds.
- `/orogeny-find` and `/orogeny-column` keep the operator, console and singleplayer-owner access rule, enforced when the command runs because NeoForge 26.4.0.x command trees only serialize vanilla permission checks.
- Added NeoForge ModDevGradle build, CI workflow and NeoForge-specific documentation. The mod is MIT licensed and keeps the original copyright notices.

## Unreleased

### Caves
- The bedrock floor stays whole: caves reaching the bottom of the world cut holes through it, filled with the deep caves' lava. Caves now stop a block over the bedrock.
- Caves under land are dry again below sea level. Since the move to Minecraft 26.4, the game filled the open space of Orogeny's caves from its own water table, which puts sea water into everything below Y 62, and only ravines and other carved caves were kept dry, so nearly every cave under the ground was flooded, and so was any cave opening or pit on low land. Caves under and right beside the sea stay flooded as before.

### New tropical biomes
- **Sunken forest**: in hot, wet country, chasms sunk into the ground like roofless caves, from round pits to ovals to long winding gorges (about 25-90 blocks wide, gorges up to ~450 blocks long), with lobed, ragged rims. Sheer walls (grey stone streaked with moss) drop 30-60 blocks from the ground around them to a flat floor under a tall, crowded jungle of giant jungle trees, bushes, vines and melons. No river runs through them: rivers and lakes keep their distance and streams only pass by, so they stay dry.
- **Pillar forest**: a crowd of tall rock pillars (pale grey, streaked white), 12-32 blocks across and 25-65 blocks tall, in clumps with open valleys between, trees growing on their flat tops; jungle trees, blossoming cherries and bamboo on the valley floors, and rivers winding between the pillars.
- Both are about as common as the jacaranda grove. Sunken forests cover about 5% of hot, wet land where no water is in the way.

### Lakes
- A lake no longer splits into two water levels with standing walls of water between them. Rivers and lakes are worked out in overlapping regions; where one region's view cut off a big basin, it saw only a small lake in a pit inside it, 70 m (7 blocks) lower, and that view was used for the pit. Now the fullest whole view of a lake is used, so the whole lake shares one level.
- Within one region, a lake grown round a smaller one inside it now takes one level with it too.

### Vegetation
- Moss carpets (and the other scattered tundra, bog, heath, scrub and polar plants) no longer float on lakes and rivers or sit on ice: they are only placed on solid ground.

### Dunes
- Dunes no longer rise as thin sand fins along ridge crests and valley floors in hilly desert. Dunes only form on flat ground, and the flatness test compared the ground on opposite sides of each spot, which reads as flat right on a crest or a valley axis; there dunes stood up as walls a few blocks wide and up to ~10 tall. The test now looks at the spread of the ground all around, so dunes stay on broad flat sand.

### Mesas
- Badlands mesas are terraced into level benches and cliffs again. The layer heights varied from place to place, so the benches tilted steeply and the terraces became a sawtooth of 45-degree ramps and steps facing back uphill, in nested rings round every hill and hollow. The strata now sit at the same heights everywhere (85-155 m thick, with only a slow, gentle regional dip), so each bench is flat and each layer ends in a cliff.
- Hoodoos are sized in blocks, like the dunes: at world scale 3 they were 1-block pins a few blocks tall, packed like a bed of nails. Every scale now gets spires 1-2 blocks wide and up to ~14 blocks tall.

## 1.1.2 (Minecraft 26.4)

### Icebergs
- Iceberg fields and ice islands are no longer cut off along straight lines. Each area's icebergs are now worked out once and saved with the world (`orogeny/iceberg_plans.bin` in the world folder), so chunks generated later, after a restart, or by pregeneration tools such as Chunky and Distant Horizons always build the same bergs. Before, the plan could come out slightly differently when it was worked out again, and chunks from the two versions met in a straight cut.
- If working out an area's icebergs fails, it is tried again by the next chunk instead of leaving that area without icebergs for the rest of the session.

Icebergs already cut in an existing world stay cut; delete those chunks to regenerate them.

### Sea floor
- Sand waves on the continental shelves look like real sand-wave fields: evenly spaced, gently curving crests that now and then end or fork, instead of blobs, loops and squiggles. They no longer run dead straight east-west or north-south where the current lines up with the world's axes. Shelves in already generated chunks keep their old sand waves, so a low step can show where new chunks meet them.

### Canyons and Yosemite
- Canyons no longer form as round patches spreading over flat ground. A canyon now takes only the walls of the valley its river runs in, a little past their tops and the floor between them, so it follows the slopes and stays off open ground. Where a river crosses flat land, no canyon forms there.
- Yosemite is much larger and follows the land: from each valley deep and steep enough to start one, it spreads up to about 5 km along the rivers and streams around it (thinning out over the last 2 km), covering each valley up its walls, with a ragged, irregular border instead of a smooth round edge.

### Biomes
- Climate groups rebalanced again, measured on a fresh world: about 12% tropical, 15.5% arid, 36% temperate, 30% continental and 6.5% polar land (1.1.1: 20, 15, 33, 25, 7). Tropical biomes start at a mean of about 21.5 °C (was 18), temperate forest gives way to taiga below about 8.6 °C, and land between 20 °C and the tropics is temperate woodland, with savanna only where trees are really sparse. Arid land stays a little above its 12% goal because this terrain's deserts really are that dry.
- Desert dunes are the same size in blocks at every world scale (about 130-230 blocks apart and up to ~16 blocks tall), so at scales 2-5 they are rolling sand hills instead of tight rings of one-block sand steps.

### Lakes
- Lakes can be much larger: up to about 22 km² (several kilometres across), ten times the old limit. Big basins that used to stay dry, or held only a small lake at the bottom, now fill. New setting `rivers.lake_max_area` (native pixels of 30 m; default 25000, was fixed at 2500).
- Lakes follow the landscape, as on Earth:
  - Water balance first: a basin keeps a full lake only if the water its catchment sheds (rain less what land and plants evaporate) is more than the lake would evaporate. Otherwise it is a closed basin with no river leaving it, holding a smaller terminal lake sized to that balance (like the Great Salt Lake), or only a shallow pan on its floor when it is very dry (salt flats in desert biomes).
  - Basins that overflow keep their lakes where ice-age glaciers scoured the ground (cold climates, high mountains), and less often elsewhere; wetter climates keep more of them. Long, branching basins (valleys the terrain happened to dam) are the likeliest to drain, through an outlet the river cuts through the rim; deep round basins keep their lakes more often.
  - In a test on terrain from a real world: warm semi-arid hills went from 10% of the land under lakes to about 3% (a few terminal lakes in closed basins), while cold, wet hills kept their lake district (4%). Setting `rivers.realistic_lakes` (default true; false fills every basin as before).
- A big lake reaching across several hydrology regions is now judged whole on the full area each region computes, so it keeps one level and isn't cut off where regions meet.

### Aspens
- Aspen groves and aspen parkland show aspens in their summer leaf, as in July: bright, slightly yellowish green, with some stands a shade darker, as neighbouring aspen clones differ. They used to be in autumn colours (yellow, orange and red). The yellow aspens among the maple forest's autumn colours are unchanged.

### Volcanoes
- Live lava runs in a channel sunk below low levees down the middle of an active flow, so it no longer stands out from the slope on a raised ridge, and it no longer breaks up into dashes where one bank was lower than the other.
- Island volcanoes' lava flows are no longer cut off in straight lines: tiles far out on a big island missed the volcano and left out their part of its flows.
- Lava flows (and the lava field biome they make) meander, pinch and swell along their length, and spread in lobed tongues at their edges, instead of running as straight, evenly widening bands.

### Structures
- Structures from other mods no longer line up in a grid. Some mods space a structure almost evenly (Dungeons and Taverns' trident trial monument sits within 10 chunks of the same spot in every 200-chunk cell), which vanilla's small oceans hide but Orogeny's wide oceans showed as a perfect lattice. In Orogeny worlds, structure sets whose separation is more than half their spacing now scatter over three quarters of each cell, with the same number of structures. Vanilla's structures and most mods' are unchanged; `/locate` matches.
- Ocean structures from other mods are recognised as ocean structures: any structure that can only start in ocean biomes is no longer dropped by the "land structure over water" check, and is thinned like vanilla's (`oceans.structure_frequency`). Dungeons and Taverns' ocean monument, which replaces vanilla's, was being dropped everywhere.

### Explorer
- The coarse map has a Climate view: the climate group of each coarse pixel (tropical, arid, temperate, continental, polar), with a legend and hover readout.

All of these change new chunks only: in an existing world, terrain, lakes and biomes won't line up where new chunks meet old ones.

## 1.1.1 (Minecraft 26.4)

### Structures
- Surface structures are rarer: each kind (villages, temples, pillager outposts, igloos, mansions, witch huts, ruined portals, shipwrecks, ocean ruins, monuments) is about 1.8 times farther apart than usual at world scale 3, so villages turn up roughly 1,000 blocks apart. The spacing grows and shrinks with world scale. New setting `structures.spacing` (default 1.8; 1 = usual spacing).
- Structures no longer sit on mountainsides or cliff faces. The steeper the ground under and around a spot, the less likely a structure starts there; flat ground always passes. Shipwrecks, ocean ruins and monuments are judged by the sea floor. New setting `structures.level_ground` (default true).
- Both rules apply to structures from other mods too, as long as they build at the surface. Underground structures (strongholds, mineshafts, trial chambers, ancient cities) are unchanged. `/locate` and maps agree with what generates.

### Biomes
- Climate groups closer to a real-world balance: about 20% tropical, 15% arid, 33% temperate, 25% continental and 7% polar land. Jungles and other tropical biomes are much more common (they now start at an average temperature of about 18 °C instead of 26 °C), and dry tropical lowlands become savanna.
- Mirage isles are now much rarer than mushroom islands (about 25 times rarer than before).

These change new chunks only; in an existing world, biomes won't line up where new chunks meet old ones.

## 1.1.0 (Minecraft 26.4)

Orogeny now runs on Minecraft 26.4 (the Deep Freeze drop) with Fabric Loader 0.20.1+ and Fabric API 0.169.3+26.4. This release also includes the river, lake and biome changes listed under 1.0.7.

### Ice caves
- Icy caves now look like vanilla 26.4's ice caves, at Orogeny's scale: walls of packed ice with calcite bands, clusters of icicles hanging from the ceilings, large packed-ice icicles in the big chambers, glowing ice crystals as the only light (no glow lichen), snow patches and brittle-ice crevasses over water. They use vanilla's ice cave ores (no dirt or granite), water and fog colours, and spawns, so strays and frostbites appear there.
- Frostbites and strays also spawn in Orogeny's cold surface biomes that are based on vanilla's snowy ones.

### More colourful biomes
- New biomes: jacaranda grove, rhododendron highland, maple forest, lavender fields, desert superbloom, alpine meadow, orchid swamp, rainbow mountains, travertine terraces, and a Scottish family: Southern Uplands, Highlands and Isle of Skye.
- Rainbow mountains are high, cold, dry ranges banded in many colours of terracotta, vast when they appear but slightly rarer than the badlands mesas.
- Travertine terraces are white calcite steps holding shallow turquoise pools, in a few spots inside geothermal basins, Yellowstone and karst.
- Isle of Skye has dark jagged ridges, basalt columns on low sea cliffs and turquoise streams; below its escarpments (and rarely in the Highlands) the ground is a landslip of grassy knolls, flat-topped blocks and dark rock spires, like the Quiraing.
- New colours for existing biomes: rusty autumn tundra with red shrubs, olive-brown moorland with clumps of purple heather, orange-brown bogs with tea-coloured water, golden steppe and prairie, turquoise lakes by glaciers and the treeline, pink brine on salt flats, silvery olive Mediterranean scrub.

Make a new world for 26.4: worlds from 1.0.x won't line up with newly generated chunks.

## 1.0.7 (Minecraft 26.3)

### Rivers and lakes
- Far fewer streams, above all in wet country and at small world scales, and streams on plains join into bigger rivers instead of running side by side to the sea. Rivers crossing long plains also end abruptly much less often. New setting `rivers.density` (default 1; 2 = about twice as many, 0.5 = about half).
- Lakes in groves (this mod's dry grassland) no longer freeze.
- Where a lake is only partly in snow country, its ice ends along the snow line in a ragged curve, never in straight lines and right angles.

### Biomes
- Biome borders are ragged and irregular instead of smooth ovals. Pale gardens keep their shape.
- The red badlands desert comes as vast deserts tens of kilometres across instead of small patches (no more common overall, so there are fewer of them), and painted mountains as whole ranges.

These change new chunks only; in an existing world, rivers and biomes won't line up where new chunks meet old ones.

## 1.0.5 (Minecraft 26.3)

### Rivers and lakes
- Only lakes in snowy biomes freeze over: biomes where it snows rather than rains and snow lies on the ground (snowy plains, snowy taiga, groves, snowy slopes, frozen peaks, jagged peaks, arctic, glaciers, snowy beaches). Lakes in cold meadows, grasslands, tundra and other biomes without snow stay open water. Each lake is decided whole by the biomes in and around it, so a mountain lake with bare rocky shores still freezes evenly.
- Lake ice that already generated in a biome without snow (worlds made before 1.0.5 froze lakes in any cold climate) melts back into water over a few minutes while players are nearby (`rivers.melt_natural_ice`, on by default). Ice you place yourself never melts this way; sea ice, icebergs and cave ice are left alone. Ice placed in those lakes before updating to 1.0.5 can't be told apart from natural ice and may melt.

## 1.0.4 (Minecraft 26.3)

### Biomes and caves
- **Yellowstone** redesigned after the real park: lodgepole pine stands with open meadows, standing dead trunks from old fires and young regrowth; pale sinter flats with sulfur specks; yellow, orange and white rock on steep faces; hot springs ringed by bands of colour like Grand Prismatic Spring (yellow with sulfur, orange with cinnabar, brown, then a white sinter apron), some boiling, and bubbling mud pots. Geysers stay.
- **Yosemite** redesigned: pale granite walls with diorite, calcite and andesite bodies, grassy ledges and waterfalls; the valley floor is open woodland of ponderosa pine, incense cedar and black oak with the odd giant sequoia, and meadow flowers.
- **Fumarole caves** replace the frostfire caves: caves melted into ice by volcanic heat under cold ground, with ice walls and icicles, snow and ice floors, magma seams, steaming sulfur pools and sulfur crusts, and a pale haze with drifting ash.
- **Deep dark infestation** replaces the deep dark incursion: the deep dark creeping up into ordinary caves 60-140 blocks underground, with sculk veins over the walls, sculk mats, sculk stalks topped with sensors, sculk dripping from the ceiling and the odd shrieker.
- **Redwood forests** are much bigger: each forest is on average about ten times the area it was.

These four biomes no longer reuse other mods' design data. Worlds made before 1.0.4 keep their already generated terrain; new chunks use the new designs. Caves already saved as frostfire caves or deep dark incursion keep their blocks, but Minecraft will log a warning for the missing biome and show a default biome there.

### Servers
- New `world.scale` setting (1 to 6, default 2) in `config/orogeny.properties` picks the scale of a world created without the create-world screen, as on a dedicated server; the world keeps its scale after that. The log reports each world's scale when it loads.
- `/orogeny-find` and `/orogeny-column` are restricted to operators (permission level 2, like `/tp`) and the server console; in singleplayer the world's owner can always use them, even with cheats off.
- The README has a "Running on a server" section (installing, choosing the scale, `level-type=orogeny\:terrain_diffusion`).

## 1.0.3 (Minecraft 26.3)

### Rivers and lakes
- Water reaches higher: rivers and lakes now form up to 6,000 m of terrain height (was 4,000 m; `rivers.max_water_m`). If your config file already sets it, your value is kept.
- Lakes in high mountain basins can be as large as any other lake (they were kept to small ponds).
- Streams follow the real downhill direction, wandering and joining like real drainage, instead of running in dead-straight parallel lines at 45 degrees on long even slopes.
- Fewer streams in very dry mountains: the minimum runoff given to high ground now shrinks in deserts.
- Lakes in cold climates (mean temperature below 0 °C at the water) freeze over: a layer of ice on top with liquid water under it (`rivers.freeze_snowy_lakes`, on by default).
- Lakes no longer stand above the ground at their shores behind stair-stepped banks. A lake that crossed the cold limit for water (-15 °C) was cut along that line, leaving its colder part as dry ground below the water; the limit now keeps or drops each lake whole. Each lake's level is also fitted to its rim as the world's blocks draw it, and the small-scale terrain noise no longer cuts dips through a rim.
- Axolotls only in lakes above 4,500 m (was 3,000 m).

### Configuration
- `config/orogeny.properties` lists every setting, grouped by topic with a comment for each. Settings missing from an existing file (from an older version) are added to its end with their defaults; your own values are kept.

### Fixes
- Canyon ravines stop short of rivers and lakes instead of cutting under them, so rivers no longer cross a ravine on a plug of rock.

## 1.0.2 (Minecraft 26.3)

### Fixes
- No lakes perched on the flanks of stratovolcanoes behind walls of water. Lakes in dormant craters and pit craters stay.

## 1.0.1 (Minecraft 26.3)

### Fixes
- Rock shelters only at the foot of real cliffs, where the ground levels out below them, and on a coarser grid: steep mountain faces are no longer pocked with dozens of overhangs.
- Mod links (homepage, source, issues) point at the renamed repository, github.com/the-ponderer757/orogeny.

## 1.0.0 (Minecraft 26.3)

First public release of Orogeny, a fork of [Terrain Diffusion](https://github.com/xandergos/terrain-diffusion-mc) by xandergos.

### Terrain
- Ported to Minecraft 26.3 with a build range of Y -64 to 2031.
- World scale (1 to 6) picked when you create a world, saved with it.
- Shelf, slope and abyss sea floor; summits eased under the build limit instead of cut flat.

### Rivers and lakes
- Hydrology from the generated terrain: streams, navigable rivers and main rivers carving their own valleys; lakes in filled basins, sitting flush with their shores.
- Deltas, oxbow lakes, alluvial fans, waterfalls, river sinks into caves; level water steps on steep ground; salt flats where arid lakes dry out.

### Oceans and coasts
- Volcanic islands drawn by the AI model, from young islands through flooded calderas and barrier-reef islands to atolls; model-drawn archipelagos; mushroom islands and mirage isles.
- Reefs, lagoons, carbonate banks, seamounts and guyots, trenches, rift seas and active margins, hydrothermal vents.
- Spits, tombolos, cuspate forelands, barrier islands, sea stacks, sea arches, sea caves and wave-cut overhangs.
- Orogeny's own iceberg fields and arctic ice islands (vanilla icebergs are off), sea ice in cold seas.

### Biomes
- 85 new surface and cave biomes placed by climate: vanilla-style patch biomes (meadow, cherry grove, dark forest, rare large pale gardens, old growth forests, dappled forest), real-world biomes (boreal forest, Siberian taiga, temperate and tropical rainforests, cloud forest, redwoods, aspen groves, steppe, prairie, tundra, bog, marsh, salt marsh, tidal flats and more), and showpieces (volcanoes and lava fields, glaciers, canyons, badlands mesas, hoodoos, dunes, karst towers in the tropics, Yellowstone with geysers, sulfur and cinnabar, Yosemite, painted mountains, white cliffs, geothermal basins).
- Active volcanoes with lava lakes in their craters and live lava streams pouring down their flows from the crater's rim.
- Landforms only appear where the terrain already suits them.

### Caves
- Orogeny's own noise caves under any terrain, measured from the ground above, with a solid roof.
- 36 cave biomes in common, uncommon, rare and very rare tiers, including vanilla's lush caves, deep dark and sulfur caves (with sulfur cubes, under volcanic ground and Yellowstone).
- Giant halls (geode hall, deep dark forest, selenite beams), ancient cities in caverns that hold them, underground lakes and lava, cenotes, blue holes, ravines, deep shafts, collapse domes and cave mouths.
- Cave formations: columns, stalactites and stalagmites, flowstone, rimstone pools, crystal rooms, boxwork, natural bridges, rock shelters, travertine terraces.

### Structures and gameplay
- Villages and outposts sit on ground pads; vanilla structures spawn everywhere except ancient cities, which stay under mountains.
- Axolotls in high alpine lakes; fish in lakes at any height; boats float back up to the surface.

### Tools and performance
- `/orogeny-explore`: browser map with relief, elevation, climate, rivers, biomes and caves views.
- `/orogeny-find`: teleport to the nearest biome, cave or landmark.
- Tiles around you are built ahead of time (`performance.prefetch_tiles`); prioritised inference queue; faster cave field.

### Inspiration
Several biomes and caves are inspired by other mods' designs and rebuilt from vanilla blocks to fit Orogeny's terrain. No code or assets from those mods are included.
- **[Terralith](https://modrinth.com/datapack/terralith)** by Stardust Labs: birch taiga, Siberian grove and taiga, forested and temperate highlands, steppe, painted mountains, white cliffs, desert oasis, blooming plateau and valley, lush valley, mirage isles, volcanoes and shield volcanoes, Yellowstone, Yosemite cliffs and lowlands; andesite, diorite, granite, tuff, frostfire, fungal, infested, thermal and mantle caves, and the underground jungle.
- **[William Wythers' Overhauled Overworld](https://modrinth.com/datapack/wwoo)**: cherry grove, boreal forest, taiga mountain, taiga clearing, autumnal forest (in the dappled forest), geothermal basins, tropical atolls; the deep dark forest and deep dark incursion caves.
- Also Biomes O' Plenty (redwoods, crystalline chasm, spider nest) and Darker Depths (molten cavern).
