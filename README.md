# Photonics — Minecraft 26.3 port

**Status: build scaffold only; not a functional Photonics port.**

This branch establishes the official Minecraft 26.3 Fabric no-remap build baseline. It does not yet include the recovered Photonics renderer, mixins, voxel passes, ReSTIR GI, temporal/spatial reuse, or denoising implementation.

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

The entrypoint classes in this scaffold are temporary no-op bootstraps. They intentionally do not pretend that the original Photonics implementation is working. The next work is to integrate the recovered source as a migration reference, replace intermediary names and obsolete Minecraft APIs, then port and test Iris/Sodium mixins one subsystem at a time.

See [PORT_26.3_SOURCE_AUDIT.md](PORT_26.3_SOURCE_AUDIT.md) for source-recovery findings and verified artifact details.

## Attribution and authorization

Photonics is an authorized port of work by Redi2Go. Preserve the original author's credit, the distinction between the original project and this port, the non-commercial restriction, and every other condition in [Port_Authorization.txt](Port_Authorization.txt). This project must not be presented or distributed as an independent replacement for the original work.
