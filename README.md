# Photonics — Minecraft 26.3 port

**Status: configuration and light-catalog migration; not a functional Photonics port.**

The Minecraft 26.3 Fabric no-remap baseline now includes configuration startup loading, default-file creation, null-safe normalization, atomic saves, and a debounced client-side file watcher. Named color/intensity/radius/falloff definitions, block selectors, priority overrides, block/tag/NBT predicates, hierarchical light groups, inherited properties, light-list assembly, and provider/observer hooks have been migrated.

The original Photonics 0.3.4 default light catalog has been restored as the starting configuration: 63 groups, 137 block selectors, 108 unique block identifiers, and 19 voxelized-block entries. A focused 26.3 registry test deserializes the resource and builds its light list. The catalog originated from the 1.21.11 build; its registry-backed 26.3 deserialization and group-expansion test now passes in CI. This is configuration/registry validation, not in-game rendering validation.

The frame-time debug entry is ported and compiles, but its Mixin accessor still needs an in-game 26.3 check. State-aware LightList lookups are available for block-state predicates and handheld-light selection, with tests confirming a default torch resolves and an unlit candle does not. A backend-neutral renderer lifecycle controller, an Iris-backed storage image/buffer allocator, and a generation-bound compute-pipeline handle are present with ownership and dispatch tests. They are not yet connected to a live Iris pipeline or Sodium hook. The renderer, voxel passes, ReSTIR GI, temporal/spatial reuse, and denoising are not active. No functional 26.3 release is claimed.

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

The common entrypoint loads configuration. The client entrypoint watches the config file, dispatches reloads to the Minecraft client thread, and closes the watcher during shutdown. The default light catalog is connected to typed group expansion, state-aware LightList lookup, and handheld-light selection data. Renderer integration remains a separate phase.

Next: port the renderer lifecycle and GPU-resource ownership, then migrate Iris and Sodium hooks against their exact 26.3 APIs. Shader compilation and runtime testing remain release gates.

See [PORT_26.3_SOURCE_AUDIT.md](PORT_26.3_SOURCE_AUDIT.md) and [DEFAULT_LIGHT_CATALOG_MIGRATION.md](DEFAULT_LIGHT_CATALOG_MIGRATION.md) for migration evidence and limitations.

## Attribution and authorization

Photonics is an authorized port of work by Redi2Go. Preserve the original author's credit, the distinction between the original project and this port, the non-commercial restriction, and every other condition in [Port_Authorization.txt](Port_Authorization.txt). This project must not be presented or distributed as an independent replacement for the original work.
