# Orogeny NeoForge

Orogeny NeoForge is the NeoForge port of [Orogeny](https://github.com/the-ponderer757/orogeny) by The_Ponderer for Minecraft 26.4. Orogeny is a Fabric mod that generates realistic, AI-drawn terrain: whole continents, mountain ranges up to Y 2031, rivers that drain real watersheds, lakes, coasts and islands, caves under every kind of ground, and 97 new surface and cave biomes, all built from vanilla blocks.

The terrain itself comes from [Terrain Diffusion](https://github.com/xandergos/terrain-diffusion-mc) by xandergos (SIGGRAPH 2026), a diffusion model trained on real elevation data. Orogeny is a fork of that mod that builds a full world on top of it. This repository is an independent, community-maintained NeoForge port of Orogeny; the original Fabric mod is maintained by The_Ponderer.

## Resumen en español

- Este repositorio es un **fork no oficial para NeoForge** de [Orogeny](https://github.com/the-ponderer757/orogeny), hecho por [danneko1](https://github.com/danneko1) con licencia **MIT**.
- Requiere **Minecraft 26.4**, **NeoForge 26.4.0.34-beta o posterior de la rama 26.4** y **Java 25**. No necesita Fabric API.
- El mod ID sigue siendo `orogeny`, por lo que los comandos, la configuración (`config/orogeny.properties`), el mundo (`orogeny:terrain_diffusion`) y los modelos (`terrain-diffusion-models`) conservan los mismos nombres que en la versión Fabric.
- Los comandos `/orogeny-find` y `/orogeny-column` están disponibles para operadores, consola y el dueño del mundo en un jugador, igual que en Fabric. En NeoForge 26.4.0.x quedan visibles en el árbol de comandos para todos, pero se rechazan al ejecutarse sin permiso.
- Al usar un mundo Orogeny por primera vez se descargan los modelos (unos 2.5 GB) desde Hugging Face. Los mundos de otros tipos no descargan modelos ni se modifican.

## Features

- **Realistic terrain at real scale.** One block is 5 to 30 real metres (you choose the world scale when you create a world). Mountains reach the 2031 build limit; the sea floor drops into a continental shelf, slope and abyss.

- **Rivers and lakes from real hydrology.** Water drains downhill over the generated terrain: streams join into rivers and main rivers that carve their own valleys, and filled basins become lakes. Rivers are wide and deep enough for boats; deltas, oxbow lakes, alluvial fans and waterfalls form where the ground calls for them.

- **Oceans, coasts and islands.** Continental shelves, reefs and atolls, barrier islands and lagoons, sea stacks, sea arches and wave-cut overhangs, spits and tombolos, rift seas, active margins with trenches, icebergs and arctic ice islands.

- **Biomes that follow the climate.** Every biome is placed from the model's temperature and rainfall, not vanilla's noise: boreal forests, temperate and tropical rainforests, cloud forests, redwoods, steppe, tundra, salt flats and glaciers, plus showpieces (Yellowstone with geysers and hot springs, Yosemite, painted mountains, white cliffs, volcanoes) that only appear where the terrain already suits them.

- **Caves under any terrain.** Orogeny's own noise caves run under every mountain (inside a peak at Y 1500 too), with cave biomes from andesite and tuff caves to fungal grottos, deep dark forests, molten caverns, glowworm grottos and giant geode halls; underground lakes, cenotes and river sinks; and cave formations (columns, flowstone, rimstone pools, crystal rooms, natural bridges).

- **Vanilla structures and mobs fit in.** Villages and outposts sit on levelled ground pads, ancient cities in caverns big enough to hold them, and vanilla's sulfur caves, lush caves and deep dark all appear.

- **A terrain explorer.** `/orogeny-explore` opens an interactive map of the world in your browser (relief, elevation, climate, rivers, biomes and caves).

## NeoForge port notes

- NeoForge 26.4 is still in beta. This port targets `26.4.0.34-beta` and Minecraft `26.4`.
- The mod uses NeoForge events instead of Fabric API callbacks: deferred registration for the biome source, density functions, placement modifiers and tree decorator; `RegisterCommandsEvent`; `ServerAboutToStartEvent`; `LevelEvent.Load`; `LevelEvent.CreateSpawnPosition`; and the server stopping events.
- The spawn is chosen by Orogeny only for Orogeny worlds. Other world types keep their vanilla spawn and do not need the AI models.
- Axolotl and inland-fish spawns and the mountain ore features are applied through NeoForge biome modifiers (`data/orogeny/neoforge/biome_modifier/`).
- The ONNX Runtime runtime (DirectML, CUDA or CPU) is embedded with NeoForge Jar-in-Jar.
- `/orogeny-find` and `/orogeny-column` check permissions when executed because NeoForge 26.4.0.x command trees only serialize vanilla permission checks.

## Which build should I use?

Three builds are attached to every release or produced by the build. All need the same Minecraft and NeoForge versions.

| Build | For | Setup |
| --- | --- | --- |
| **windows** (recommended) | Windows with any modern GPU (DirectML) | None |
| **cuda** | NVIDIA GPUs on Linux (or Windows if you prefer CUDA) | [CUDA + cuDNN install](CUDA_INSTALL.md) |
| **cpu** | Everything else; uses CoreML on Apple Silicon Macs | None |

The CPU build works everywhere but is slow except on Apple Silicon Macs.

## Requirements

- Minecraft 26.4 with [NeoForge](https://neoforged.net/) 26.4.0.34-beta or newer 26.4 build. Beta builds of NeoForge can change; use the version named in the release notes if a newer beta does not load the mod.
- Java 25 or newer
- A GPU with about 2 GB of free VRAM (2.5 GB to keep all three models loaded, see `inference.offload_models`)
- About 2.5 GB of extra RAM for the models (raise Minecraft's memory allocation if needed)
- An internet connection the first time you load an Orogeny world, to download the models (about 2.5 GB) into `.minecraft/terrain-diffusion-models` (or `terrain-diffusion-models` in the server directory)

## Getting started

1. Put the jar for your build in your NeoForge `mods/` folder. No Fabric API or other dependency is needed.

2. Launch Minecraft once while online and create or load an Orogeny world so the models can download.

3. Create a world. **Orogeny** is already selected as the world type; when you press **Create New World**, pick a **World Scale** (2 is recommended).

4. The first chunks take a little longer while the models warm up. Spawn is placed on land near the origin.

### World scale

Each world saves its scale (1 to 6); on a dedicated server, set it with `world.scale` before the world is created (see [Running on a server](#running-on-a-server)). Scale `n` means one block is `30 / n` metres, so higher scales spread the same terrain over more blocks: taller mountains, longer rivers, bigger everything. Scale 2 is a good balance. Lower scales run the AI model more often (more GPU load); higher scales make taller worlds (more CPU and memory load).

## Running on a server

Orogeny generates the world on the server, so the server is where it needs to be installed. Players can join without it.

1. Put the Orogeny jar for the server's system in the server's `mods/` folder. The server does the terrain generation, so it needs the GPU (or uses the CPU build), the extra memory and the one-time model download listed under Requirements.

2. Start the server once so it generates `config/orogeny.properties`, then stop it.

3. Choose the world scale in `config/orogeny.properties` (`world.scale`, 1 to 6, default 2). It is read only when the world is first created; after that the world keeps its scale.

4. In `server.properties`, set the world type to Orogeny and point `level-name` at a world that doesn't exist yet (or delete the old one):

```
level-type=orogeny\:terrain_diffusion
```

5. Start the server. The log shows `Orogeny: world scale N` once the world loads.

`/orogeny-find` (which teleports) and `/orogeny-column` are for operators on a server, like `/tp`; in singleplayer the world's owner can always use them, even with cheats off. `/orogeny-explore` opens its map on the server's own machine (127.0.0.1), so it is only useful when you play on the same computer as the server.

## Commands

| Command | What it does |
| --- | --- |
| `/orogeny-explore` | Starts the terrain explorer and prints a link (`http://localhost:19801`) to open it in your browser. |
| `/orogeny-find biome <name>` | Teleports you to the nearest patch of a biome. |
| `/orogeny-find cave <name>` | Teleports you to the nearest cave biome or cave site of that kind. |
| `/orogeny-find <feature>` | Teleports you to the nearest landmark: volcanoes, deltas, atolls, iceberg fields and more (press Tab for the list). |
| `/orogeny-column` | Debug: prints what the generator did to the column you're standing in (rivers, lakes, ground levels). |

## Configuration

Settings live in `config/orogeny.properties`, created on first launch with comments for every option. The ones you're most likely to change:

```
# "gpu", "cpu", or "auto" (try the GPU, fall back to the CPU).
inference.device=gpu

# Keep only one model on the GPU at a time (about 1.5-2 GB of VRAM). With 4 GB or more free, set this to false:
# all three models stay loaded and tiles build noticeably faster.
inference.offload_models=true

# Build the terrain around you ahead of time while the GPU is otherwise idle.
performance.prefetch_tiles=true

# Size multiplier for the patch biomes (meadow, dark forest, birch forest ...).
biomes.size=2.5
```

Rivers, lakes, oceans, landforms and caves each have their own switches (`rivers.*`, `oceans.*`, `landforms.*`, `caves.*`). Changes only affect newly generated chunks.

## Common issues

**Chunks load slowly at first.** Every new 256-block tile runs the AI model. Leave `performance.prefetch_tiles` on, and on a GPU with room to spare set `inference.offload_models=false`.

**A dynamic link library (DLL) initialization routine failed.** Update Java to the newest release (Java 25 or newer).

**LoadLibrary failed with error 126** *(CUDA build only).* CUDA or cuDNN isn't installed correctly; see [CUDA_INSTALL.md](CUDA_INSTALL.md).

**`Failed to load terrain-diffusion models`.** Usually out of memory: give Minecraft about 2.5 GB more RAM.

**Not compatible with Terra or other world-type mods.** Orogeny replaces the overworld generator for its own world type; other world types are untouched.

**The game says the mod needs a different NeoForge version.** This port targets Minecraft 26.4 and NeoForge 26.4.0.34-beta. If a newer NeoForge 26.4 beta changes its API, use the version from the release notes until the port is updated.

Report problems with this port on the [fork's issue tracker](https://github.com/danneko1/orogeny-neoforge/issues). Problems that also happen in the original Fabric mod can be reported on [Orogeny's issue tracker](https://github.com/the-ponderer757/orogeny/issues).

## Building from source

The build needs Java 25 and an internet connection (it fetches the pinned model manifest from Hugging Face).

```
./gradlew build -PuseDml=true    # windows (DirectML), the default
./gradlew build -PuseCuda=true   # cuda
./gradlew build -PuseCpu=true    # cpu (and CoreML on macOS)
./gradlew buildAll               # all three
```

Jars appear in `build/libs/` as `orogeny-neoforge-<version>-<build>+26.4.jar`. The windows build uses `libs/onnxruntime-dml.jar` from this repository; see the [ONNX Runtime build docs](https://onnxruntime.ai/docs/build/inferencing.html) and the [DirectML requirements](https://onnxruntime.ai/docs/execution-providers/DirectML-ExecutionProvider.html#build) to build it yourself.

Development runs:

```
./gradlew runClient
./gradlew runServer
```

## Credits and license

- **Orogeny** (the mod this port is based on): [The_Ponderer](https://github.com/the-ponderer757/orogeny), MIT license.
- **Terrain Diffusion** (the AI model and the original mod): [xandergos](https://github.com/xandergos/terrain-diffusion-mc), MIT license. The models are downloaded from [xandergos/terrain-diffusion-30m-onnx](https://huggingface.co/xandergos/terrain-diffusion-30m-onnx).
- **NeoForge port**: [danneko1](https://github.com/danneko1), MIT license.
- Several biome and cave ideas are inspired by Terralith, Biomes O' Plenty, William Wythers' Overhauled Overworld, Darker Depths and vanilla Minecraft. Orogeny's versions are its own designs, built with vanilla blocks only; no code, assets or data from those mods are included.

This fork is released under the MIT license; see [LICENSE.txt](LICENSE.txt). The original copyright notices are kept and the NeoForge port adds its own.
