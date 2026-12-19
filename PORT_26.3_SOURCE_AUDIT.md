# Photonics 26.3 Source Reconstruction Audit

**Date:** 2026-12-19  
**Target:** Minecraft 26.3 / Fabric  
**Binary reference:** `Photonics-0.3.4 (1).jar` on `main`  
**Source reference:** [DissipateIn/Photonics-1.20.1](https://github.com/DissipateIn/Photonics-1.20.1)  
**Original project:** [Redi2Go/Photonic](https://github.com/Redi2Go/Photonic)

## Executive finding

The 26.3 repository currently contains the compiled Photonics JAR and runtime dependency JARs, but no source project or Gradle build. The 1.20.1 repository provides a substantial source reference. It is not a drop-in 26.3 project: it is a Forge 1.20.1 port whose history says it was reconstructed from Photonics 0.3.4 / NeoForge 1.21.1.

A structural inventory of the 26.3 JAR shows **186 class files / 142 top-level classes**. The 1.20.1 source tree contains **141 Java source files**. Comparing top-level class paths yields **129 shared classes**, **12 classes present only in the 1.20.1 source**, and **13 classes present only in the 26.3 JAR**. This strongly indicates that the older source is a useful reconstruction base for the core implementation, while the 26.3-specific entrypoint and rendering/mixin integration must be recovered separately.

## Inventory

### 1.20.1 source repository

- 371 tracked tree entries.
- 141 Java source files.
- 36 shader source files (`.glsl`, `.fsh`, `.vsh`, `.csh`).
- ForgeGradle 6 project, Java 17 toolchain, Forge 47.4.10.
- Oculus 1.8.0 and Embeddium 0.3.31 compile/runtime dependencies.
- Existing CI workflow targets Forge 1.20.1, not Fabric 26.3.

### 26.3 binary repository

- Photonics JAR: 676,524 bytes; SHA-1 `47ea36a50b0033ee61916622ed318af53799920c`.
- Uploaded dependency JARs: Fabric API 0.170.0+26.3, Iris 1.12.3+mc26.3, Sodium 0.9.4+mc26.3.
- No Java sources, Gradle wrapper, build scripts, or CI workflow currently exist on `main`.

## Class-level delta

### Present in the 26.3 JAR, absent from the 1.20.1 source tree

- `PhotonicsClient` — Fabric entrypoint replacing the Forge entrypoint.
- `PhotonicsModMenu` — Fabric Mod Menu integration.
- `CompositeRendererPassMixin`
- `DebugScreenOverlayAccessor`
- `FabricModelAccessMixin`
- `GlCommandEncoderMixin`
- `GlRenderPassAccessor`
- `InventoryAccessor`
- `LevelRendererAccessor`
- `SodiumProgramsMixin`
- `SodiumProgramsPassMixin`
- `SodiumShaderMixin`
- `TextureViewAndSamplerAccessor`

### Present in the 1.20.1 source tree, absent from the 26.3 JAR

- `PhotonicNeoForge` — Forge entrypoint.
- `VoxelTerrainPrograms` and `SodiumTerrainPipelineAccessor` — older Embeddium/Oculus terrain integration.
- `Compat` and `SemVer` — compatibility helpers not present as top-level classes in the 26.3 binary.
- `BlockModelRendererMixin`, `GameRendererAccessor`, `GameRendererMixin`, `IrisChunkProgramOverridesMixin`, `VertexBufferMixin`, `TriConsumer`, and `IntIntBiConsumer`.

The class delta identifies the areas to reconstruct from the 26.3 binary: Fabric lifecycle, Mod Menu, Minecraft 26.3 model/render access, Iris composite render-pass hooks, and Sodium program hooks. It also identifies older hooks that should not be carried over without proving they are still needed.

## Resource-level delta

The 26.3 JAR contains the Photonics shader, ReSTIR, voxel schematic, and shader-pack patch resource families found in the 1.20.1 source repository. The loader metadata differs as expected: the 1.20.1 source has Forge `META-INF/mods.toml`; the 26.3 binary has `fabric.mod.json`. The old schematic shader pair (`schematic6` / `schematic7`) is represented by a consolidated `schematic.vsh` in the 26.3 JAR. The binary also carries its own `photonics.mixins.json`.

This was a ZIP central-directory inventory only; shader/resource contents inside the binary have not yet been extracted and compared byte-for-byte.

## Compatibility risks

1. **Loader and lifecycle:** replace Forge entrypoint/config registration with the actual Fabric entrypoint and Fabric APIs used by the 26.3 binary.
2. **Iris 1.12.3:** the 26.3 dependency is a major Iris rewrite adding Vulkan support. Older Oculus/Iris mixin targets and OpenGL-only assumptions need verification against this version.
3. **Sodium 0.9.4:** the 26.3 binary has dedicated Sodium program/pass/shader mixins; the older Embeddium terrain-pipeline hooks are not equivalent.
4. **Minecraft rendering API:** the 26.3 binary has new render-command encoder, render-pass, texture-view, and sampler accessors. These must be ported from the 26.3 binary rather than approximated using 1.20.1 render APIs.
5. **Shader resources:** preserve the existing Photonics ReSTIR/voxel logic initially; make shader changes only after resource extraction and compile-time validation against the 26.3 Iris pipeline.

## Recommended implementation order

1. Recover/decompile the 26.3-only classes and read the binary's Fabric metadata and mixin configuration.
2. Reconstruct the 26.3 Gradle/Fabric Loom project with exact Minecraft, Fabric Loader, Fabric API, Iris, Sodium, Java, and mappings versions.
3. Bring forward the 129 shared core classes from the 1.20.1 source reference, applying only verified 26.3 API changes.
4. Rebuild the 13 26.3-specific classes and reconcile the 12 older classes that are no longer present.
5. Restore and compare shader/assets, then compile and run client smoke tests.
6. Add CI that fails on compilation errors and publishes the JAR and logs.

## Provenance and release requirements

The source repository contains a port authorization document that requires clear credit to Redi2Go, a distinct port name, a visible link to the original project, and non-commercial distribution. Preserve those conditions in repository documentation and release metadata.

## Validation status

- Repository and tree inventory: complete.
- 26.3 JAR ZIP entry/class-name inventory: complete.
- Class-level source/binary comparison: complete.
- Binary class decompilation and resource-content comparison: pending.
- 26.3 Gradle reconstruction: pending.
- Compile, launch, Iris/Sodium integration, and in-game rendering tests: pending.

No claim of a successful 26.3 source build or runtime test is made by this audit.


## Additional validation of the source reference

The latest 1.20.1 source commit (`d98d8345f572911c326713a167919524dc165bb9`) has a completed GitHub Actions build run (`50463982659`) with a successful Gradle `build` task and a 599,209-byte `photonics-forge-1.20.1` artifact. This validates Java compilation and packaging for the Forge 1.20.1 target only; it does not validate 26.3 or in-game behavior.

The successful build emitted 10 compiler warnings. The most important is:

- `ProgramIdMixin.java:20`: Mixin annotation processing could not find the target for the `@Shadow` field `$VALUES` in `net.irisshaders.iris.shaderpack.loading.ProgramId`.

The remaining warnings concern deprecated Minecraft `ResourceLocation` constructors and the Forge `ModLoadingContext.get()` call. The missing-shadow warning must be investigated against the actual runtime Iris/Oculus class before treating the older port as runtime-clean. The 26.3 binary does include a `ProgramIdMixin` class, but its bytecode and mixin configuration have not yet been decompiled, so its exact 26.3 implementation is still unverified.


## Recovery automation status

A Java 25 / Vineflower 1.12.0 GitHub Actions workflow has been added at `.github/workflows/recover-photonics-26.3.yml`. It decompiles the checked-in Photonics JAR, restores non-class runtime resources, packages the result as a 14-day workflow artifact, and does not automatically commit decompiled files. The workflow is active, but no run/artifact has been produced yet; it currently needs a manual **Actions → Recover Photonics 26.3 sources → Run workflow** dispatch (the GitHub connector used for this audit cannot dispatch workflows).

The audit and workflow are in [PR #1](https://github.com/DissipateIn/Photonics-26.3/pull/1). It remains open and has not been merged into `main`.
