# Photonics — Minecraft 26.3 port

**Status: partial configuration foundation; not a functional Photonics port.**

The project establishes the Minecraft 26.3 Fabric no-remap build baseline and now includes configuration startup loading, default-file creation, null-safe normalization, atomic save support, and a debounced client-side file watcher that dispatches reloads onto the Minecraft client thread. Named color/intensity/radius/falloff definitions and lazy *name references are now typed; block selector strings, priority overrides, and 26.3 block/tag/NBT predicate models are now ported; hierarchical group expansion and runtime registration are still pending. The recovered renderer, mixins, voxel passes, ReSTIR GI, temporal/spatial reuse, and denoising implementation are not active.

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

The CI workflow performs the same build and verifies the generated JAR metadata. This repository currently uses a Gradle installation in CI rather than a checked-in wrapper.

## Porting boundary

The common entrypoint now loads the 26.3 configuration foundation. The client entrypoint now starts and stops the config watcher with the client lifecycle, but still does not activate rendering. The configuration schema currently preserves defines and lights as structured JSON to avoid data loss while the 1.21.11 variable and block-predicate semantics are migrated. The next work is to port typed light definitions and block-state predicates, then connect configuration reloads and providers to runtime light registration. Iris/Sodium hooks remain a later, separately validated phase.

See [PORT_26.3_SOURCE_AUDIT.md](PORT_26.3_SOURCE_AUDIT.md) for source-recovery findings and verified artifact details.

## Attribution and authorization

Photonics is an authorized port of work by Redi2Go. Preserve the original author's credit, the distinction between the original project and this port, the non-commercial restriction, and every other condition in [Port_Authorization.txt](Port_Authorization.txt). This project must not be presented or distributed as an independent replacement for the original work.
