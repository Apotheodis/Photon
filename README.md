# Photonics — Minecraft 26.3 port

**Status: configuration and light-catalog migration; not a functional Photonics port.**

The Minecraft 26.3 Fabric no-remap baseline now includes configuration startup loading, default-file creation, null-safe normalization, atomic saves, and a debounced client-side file watcher. Named color/intensity/radius/falloff definitions, block selectors, priority overrides, block/tag/NBT predicates, hierarchical light groups, inherited properties, light-list assembly, and provider/observer hooks have been migrated.

The original Photonics 0.3.4 default light catalog has been restored as the starting configuration: 63 groups, 137 block selectors, 108 unique block identifiers, and 19 voxelized-block entries. A focused 26.3 registry test deserializes the resource and builds its light list. The catalog originated from the 1.21.11 build; its registry-backed 26.3 deserialization and group-expansion test now passes in CI. This is configuration/registry validation, not in-game rendering validation.

The frame-time debug entry is ported and compiles, but its Mixin accessor still needs an in-game 26.3 check. State-aware LightList lookups are available for block-state predicates and handheld-light selection, with tests confirming a default torch resolves and an unlit candle does not. The Iris pipeline lifecycle now probes backend capabilities and initializes lifecycle-owned BlockRegistry, LightRegistry, and WorldRegistry instances, including block, chunk, light, mapping, and spatial-bin storage buffers. WorldRegistry listens for client chunk load/unload and world unload, scans 16³ sections, tracks traced lights, compiles spatial bins at end-of-world tick, and stages buffer uploads. Single-block state changes are now forwarded through a client-only LevelChunk Mixin, but no Iris render/compute pass consumes the buffers. The renderer, voxel passes, ReSTIR GI, temporal/spatial reuse, and denoising are not active. No functional 26.3 release is claimed.

## Toolchain

The baseline follows the official [Fabric 26.3 example project](https://github.com/FabricMC/fabric-example-mod/tree/26.3):

- Minecraft 26.3
- Java 25
- Fabric Loader 0.20.1
- Fabric Loom no-remap plugin 1.19-SNAPSHOT
- Gradle 9.8.2
- Fabric API 0.170.0+26.3
- Iris 1.12.3+26.3 Fabric
- Sodium 0.9.4+26.3 Fabric

Iris and Sodium are pinned to their Modrinth Maven version IDs and are compile-only dependencies. Users provide the runtime mods in their Fabric instance.

## Build

Install JDK 25 and Gradle 9.8.2, then run:

```sh
gradle clean build
```

The CI workflow performs the same build, runs the JUnit suite, and verifies the generated JAR metadata. This repository currently uses a Gradle installation in CI rather than a checked-in wrapper.

## Porting boundary

The common entrypoint loads configuration. The client entrypoint watches the config file, dispatches reloads to the Minecraft client thread, and closes the watcher during shutdown. The default light catalog is connected to typed group expansion, state-aware LightList lookup, and handheld-light selection data. The client renderer lifecycle initializes the block/light/world registries. Vanilla client chunk/world lifecycle events now feed the sparse PChunk table and traced-light list; Sodium chunk hooks and shader-pass binding remain outstanding.

Next: validate the LevelChunk Mixin in a launched client, port Sodium 0.9.4 chunk ingestion, then bind the staged buffers to verified Iris pipeline phases. After that, compile the shaders and run OpenGL/Vulkan client tests.

See [PORT_26.3_SOURCE_AUDIT.md](PORT_26.3_SOURCE_AUDIT.md) and [DEFAULT_LIGHT_CATALOG_MIGRATION.md](DEFAULT_LIGHT_CATALOG_MIGRATION.md) for migration evidence and limitations.

## Attribution and authorization

Photonics is an authorized port of work by Redi2Go. Preserve the original author's credit, the distinction between the original project and this port, the non-commercial restriction, and every other condition in [Port_Authorization.txt](Port_Authorization.txt). This project must not be presented or distributed as an independent replacement for the original work.


## Automated Minecraft client smoke test

The repository now includes a GitHub Actions workflow that launches Minecraft 26.3 with Fabric, Fabric API, Iris 1.12.3, Sodium 0.9.4,
and the built Photonics JAR using HeadlessMC and a virtual display. The optional runtime probe creates a singleplayer world, changes a block on the
integrated server, confirms the client receives it, and checks the LevelChunk
update Mixin. See [MINECRAFT_RUNTIME_TESTING.md](MINECRAFT_RUNTIME_TESTING.md)
for coverage and limitations. The CI runtime uses Mesa llvmpipe through an Xorg dummy display. Iris falls
back to software Vulkan 1.4 because Minecraft's OpenGL GLX visual selection
still fails. Physical GPU, hardware OpenGL, and shaderpack validation remain
separate gates.
