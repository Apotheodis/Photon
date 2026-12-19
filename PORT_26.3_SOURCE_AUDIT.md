# Photonics 26.3 Repository and Source-Recovery Audit

**Date:** 2026-12-19  
**Intended target:** Minecraft 26.3 / Fabric  
**Binary inspected:** `Photonics-0.3.4 (1).jar` from this repository's `main` branch  
**Recovered source:** latest successful Actions artifact from PR #1  
**Related source reference:** [DissipateIn/Photonics-1.20.1](https://github.com/DissipateIn/Photonics-1.20.1)  
**Original project credit:** [Redi2Go/PhotonicEngine](https://github.com/Redi2Go/PhotonicEngine)

## Executive finding

**The Photonics JAR currently stored in this repository is not a Minecraft 26.3 build.** Its embedded `fabric.mod.json` identifies it as Photonics `0.3.4+1.21.11`, requires Minecraft `~1.21.11`, requires Iris `>=1.10.5+1.21.11-fabric`, and requires Java 21 or newer. The repository's uploaded Fabric API, Iris, and Sodium JARs are for Minecraft 26.3. The repository therefore currently mixes a Photonics 1.21.11 binary with 26.3 dependencies.

This is a hard compatibility blocker, not a minor version-label issue. The 1.21.11 binary must not be treated as a working 26.3 port or used as proof that Photonics loads against Iris 1.12.3 / Sodium 0.9.4 on 26.3.

The recovery workflow has now successfully decompiled the checked-in JAR and restored its resources. The recovered tree contains **142 Java files**, **140 runtime resource files**, and **88 shader files**. It is a useful implementation baseline for the 1.21.11 build, but it is not yet a 26.3 source tree.

## Repository and dependency inventory

The 26.3 repository's `main` branch still contains the uploaded Photonics and dependency JARs, but no Gradle project, wrapper, Java source tree, or build workflow. The binary details are:

- Photonics JAR: 676,524 bytes.
- SHA-1: `47ea36a50b0033ee61916622ed318af53799920c`.
- Embedded mod version: `0.3.4+1.21.11`.
- Embedded Minecraft dependency: `~1.21.11`.
- Embedded Iris dependency: `>=1.10.5+1.21.11-fabric`.
- Embedded Java dependency: `>=21`.
- Entrypoints: `PhotonicsClient`, `Photonics`, and Mod Menu integration.
- Mixin config: `photonics.mixins.json`.

The repository's uploaded dependency JARs are Fabric API `0.170.0+26.3`, Iris `1.12.3+mc26.3`, and Sodium `0.9.4+mc26.3`. Their target versions do not match the Photonics binary's declared target.

## Recovered source inventory

The successful Vineflower recovery produced:

- 142 Java source files.
- 140 runtime resource files copied from the original JAR.
- 88 shader source files (`.glsl`, `.fsh`, `.vsh`, `.csh`).
- 27 voxel schematic (`.vox`) resources.
- 41 mixin configuration entries (39 unique class names; two names appear in both common and client lists).

The shader resources include the ReSTIR pipeline: reservoir sampling, temporal accumulation, spatial reuse passes, ReSTIR lighting, and a denoising pass with an à-trous filter. The recovered resources also include voxel rendering and shader-pack patch families for Photon and BSL v10.1.

The recovered Java source is not yet cleanly buildable as a 26.3 project. Vineflower emitted intermediary Minecraft identifiers such as `class_310`, `method_...`, and `field_...`: the tree contains 131 distinct `class_####` symbols and 860 occurrences. Those names belong to the pre-26 Minecraft mapping era. Minecraft 26.3 uses unobfuscated game names, so this source requires a deliberate mapping/API migration rather than a simple Gradle wrapper around the recovered files.

The source also contains extensive direct Iris integration. Important hooks include `IrisRenderingPipelineMixin`, `ProgramIdMixin`, `CompositeRendererPassMixin`, `SodiumProgramsMixin`, `SodiumProgramsPassMixin`, and `SodiumShaderMixin`. These target the 1.21.11-era Iris/Sodium API surface and must be checked against Iris 1.12.3 and Sodium 0.9.4 before reuse.

## Important code-level findings

- `PhotonicsClient` is the Fabric client entrypoint and registers a frame-time debug overlay.
- `Photonics` is the Fabric main entrypoint and initializes mod metadata/config paths.
- `Raytracer` owns shader-pack selection, patch selection, buffer tracking, world registry, render dispatch, and renderer lifecycle.
- `RenderDispatcher` consumes Iris rendering pipeline state and custom uniforms, and binds Photonics GI textures.
- `SodiumProgramsMixin` adds Photonics voxel/shadow-voxel terrain render-pass routing and a shadow framebuffer path.
- `CompositeRendererPassMixin` redirects Iris framebuffer binding when Photonics has an active custom framebuffer.
- `ProgramIdMixin` extends Iris's `ProgramId` enum through a shadow of `$VALUES` and an `@Invoker("<init>")`. This is a fragile compatibility point and must be validated against the exact Iris target. The older 1.20.1 reference build already reported an unresolved `$VALUES` shadow warning; do not assume this hook is safe.

## Version migration implications

Minecraft 26.3 is not an incremental source-compatible update from 1.21.11. Fabric's 26.3 developer guidance specifies the newer Loom/Gradle toolchain and Fabric's mapping migration documentation explains that 26.1+ uses unobfuscated Minecraft names rather than the older Yarn/intermediary mapping workflow. Iris 1.12.3 for 26.3 is also a major rewrite adding Vulkan support.

Consequently, the 26.3 port needs at least these workstreams:

1. **Correct project baseline:** create a Fabric 26.3 no-remap Loom project using Java 25 and a Gradle/Loom combination supported by the official Fabric 26.3 guidance.
2. **Minecraft API migration:** translate the recovered 1.21.11 source away from intermediary names, then update every changed Minecraft API and mixin target for 26.3.
3. **Iris migration:** revalidate every Iris mixin and API dependency against Iris 1.12.3. In particular, do not assume OpenGL-only assumptions or the old framebuffer/program APIs remain valid under the Vulkan-capable renderer.
4. **Sodium migration:** port and validate the terrain pass, shader, and program hooks against Sodium 0.9.4.
5. **Shader validation:** preserve the recovered ReSTIR and voxel algorithms initially, then compile every Photonics shader and each patch family against the 26.3 Iris pipeline. The resource extraction itself does not establish shader compatibility.
6. **Runtime verification:** launch a 26.3 client with the exact Fabric API/Iris/Sodium versions, test shader-pack enable/disable and reload paths, then verify voxel passes, GI buffers, temporal/spatial ReSTIR reuse, and denoising.

Official references:
- [Fabric: Minecraft 26.3 development guidance](https://www.fabricmc.net/2026/09/15/263.html)
- [Fabric: migrating mappings](https://docs.fabricmc.net/develop/porting/mappings/index)
- [Iris 1.12.3 for Fabric 26.3](https://modrinth.com/mod/iris/version/1.12.3%2B26.3-fabric)

## 1.20.1 source reference

The separate `DissipateIn/Photonics-1.20.1` repository remains useful for understanding the core implementation and historical evolution, but it is a Forge 1.20.1 project (ForgeGradle 6, Java 17, Forge 47.4.10, Oculus 1.8.0, Embeddium 0.3.31). It contains 141 Java files and 36 shader files. It is not a direct 26.3 build base.

Its latest inspected CI build completed successfully for Forge 1.20.1 only. It emitted 10 warnings, including the unresolved Iris `ProgramIdMixin` `$VALUES` shadow warning. That build is not evidence of 26.3 compatibility.

The source reference's `Port_Authorization.txt` requires prominent Redi2Go credit, a clear distinction as a port, a link to the original project, non-commercial distribution, and compliance with the author's retained IP rights and revocation terms. Preserve these requirements in the port documentation and releases.

## Recovery workflow and artifact

PR #1 added a Java 25 / Vineflower 1.12.0 GitHub Actions recovery workflow. The latest observed run for commit `39d713213e06ec6724b72e10636411a2dc783c` completed successfully:

- Run: [50465955999](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50465955999)
- Artifact: `photonics-26.3-recovered-source`
- Artifact size: 719,548 bytes (GitHub artifact archive; contains the recovered source ZIP).
- Artifact SHA-256: `d87a8985881da068c50b15d102ef6a66989ca0579855771ef2e12ff0cf9cb112`.
- Recovered inner ZIP: 842,252 bytes; 508 entries.

Inspection found that the initial workflow extracted all Vineflower output—including non-Java resources—into `src/main/java`, duplicating resources already restored to `src/main/resources`. The workflow is being corrected to extract only `.java` files from the decompiler output before restoring original resources.

The audit/recovery work is in [PR #1](https://github.com/DissipateIn/Photonics-26.3/pull/1). It remains open and has not been merged. No 26.3 Gradle build, successful compile, client launch, shader compile, or in-game rendering test has been completed.

## Next implementation order

1. Correct and rerun source recovery so the source archive has clean Java/resource separation.
2. Create a 26.3 build scaffold with the official no-remap Loom toolchain and exact dependencies.
3. Use the recovered 1.21.11 source as the primary code reference; use the 1.20.1 repository only to resolve historical intent where decompilation is unclear.
4. Migrate Minecraft APIs and mixins, then Iris and Sodium integrations.
5. Compile and validate ReSTIR/voxel shader resources, including each supported patch family.
6. Add automated compile checks and a client smoke-test checklist before publishing a 26.3 release.

No claim of a successful 26.3 build or runtime test is made by this audit.
