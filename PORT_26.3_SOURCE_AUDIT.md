# Photonics 26.3 Repository and Source-Recovery Audit

**Date:** 2026-12-19  
**Intended target:** Minecraft 26.3 / Fabric  
**Binary inspected:** `Photonics-0.3.4 (1).jar` from this repository's `main` branch  
**Recovered source:** successful Actions run #5 from the source-recovery workflow  
**Current main commit at audit update:** `e0ea5b3193f782ada75e2228dac9ff4e0ad19ec1`  
**Related source reference:** [DissipateIn/Photonics-1.20.1](https://github.com/DissipateIn/Photonics-1.20.1)  
**Original project credit:** [Redi2Go/PhotonicEngine](https://github.com/Redi2Go/PhotonicEngine)

## Executive finding

**The Photonics JAR currently stored in this repository is not a Minecraft 26.3 build.** Its embedded `fabric.mod.json` identifies it as Photonics `0.3.4+1.21.11`, requires Minecraft `~1.21.11`, requires Iris `>=1.10.5+1.21.11-fabric`, and requires Java 21 or newer. The repository's uploaded Fabric API, Iris, and Sodium JARs are for Minecraft 26.3. The repository therefore currently mixes a Photonics 1.21.11 binary with 26.3 dependencies.

This is a hard compatibility blocker, not a minor version-label issue. The 1.21.11 binary must not be treated as a working 26.3 port or used as proof that Photonics loads against Iris 1.12.3 / Sodium 0.9.4 on 26.3.

The source-recovery workflow has completed successfully and is merged into `main`. The latest clean artifact contains 142 Java files and the original runtime resources in a separate resources tree. It is a useful implementation baseline for understanding the 1.21.11 implementation, but it is not yet a 26.3 source tree.

## Repository and dependency inventory

The 26.3 repository's `main` branch now contains a Fabric no-remap Gradle scaffold and a CI build workflow, in addition to the uploaded Photonics/dependency JARs, authorization file, audit, and source-recovery workflow. It still has **no migrated Photonics renderer source tree and no 26.3 runtime/shader test workflow**. The scaffold compiles only two temporary no-op entrypoints; it does not compile or validate the recovered Photonics implementation. No Gradle wrapper is checked in; CI installs Gradle 9.8.2 directly.

The binary details are:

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

The recovered Java source is not yet cleanly buildable as a 26.3 project. Vineflower emitted intermediary Minecraft identifiers such as `class_310`, `method_...`, and `field_...`: the tree contains 131 distinct `class_####` symbols and 860 occurrences, 391 `method_####` references, and 183 `field_####` references. Class identifiers occur across 45 Java files, method identifiers across 30, and field identifiers across 23. Those names belong to the pre-26 Minecraft mapping era. Minecraft 26.3 uses unobfuscated game names, so this source requires a deliberate mapping/API migration rather than a simple Gradle wrapper around the recovered files.

A focused mixin inventory finds 39 unique mixin/accessor targets. By target annotation and naming, 16 are Iris-facing, 5 Sodium-facing, 15 Minecraft/Fabric-facing, and 3 need manual classification. These counts are a triage aid, not a compatibility assessment.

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

## Recovery workflow and artifact — verified status

PR #1, [Add Photonics 26.3 source audit and recovery workflow](https://github.com/DissipateIn/Photonics-26.3/pull/1), and PR #2, [Reconcile Photonics source-recovery audit](https://github.com/DissipateIn/Photonics-26.3/pull/2), were **merged into `main`**. PR #3, [Establish Minecraft 26.3 no-remap build scaffold](https://github.com/DissipateIn/Photonics-26.3/pull/3), is also **merged**. Current `main` is `d7edeaa55fa1affe0a5a9a3832c5a480b92f6a13` after PR #4 merged.

The merged workflow uses Java 25 and Vineflower 1.12.0. Its corrected extraction copies only `.java` entries from the decompiler output into `src/main/java`, then restores original non-class runtime resources into `src/main/resources`. This prevents the earlier duplication of resources under the Java source directory.

The latest verified workflow run is [run #5](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50467211408), on source commit `42fef095221bb6302fea6e776ee39c3520f27f67`. It completed successfully and produced artifact `photonics-26.3-recovered-source`:

- GitHub artifact ID: `17301577042`.
- Outer GitHub artifact size: 420,744 bytes.
- SHA-256: `ef7bc1b28ff4da953738fb48557103317a8309e7a17c03dcf295a3ccc5178de4`.
- Expiration: 2027-01-02.
- The inner source ZIP was inspected: 340 entries, 142 Java files, and 167 resource entries including directory entries; Java and runtime resources are cleanly separated.

The earlier artifact/run recorded in the initial version of this audit was superseded by run #5 and must not be used as the current recovery result.

**Validation boundary:** the scaffold's Java 25 / Gradle 9.8.2 build and generated `fabric.mod.json` metadata verification passed in [Actions run #1](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50468205872). The resulting scaffold JAR contains only the two temporary no-op entrypoints, metadata, and authorization notice. This proves the build toolchain and packaging path work; it does **not** compile or run the recovered Photonics renderer. No 26.3 client launch, Photonics shader compilation, or in-game rendering test has been completed. No functional 26.3 compatibility claim is made.

## PR #4 validation and recovered-source migration reference

PR #4, [Record scaffold validation and source migration inventory](https://github.com/DissipateIn/Photonics-26.3/pull/4), is **merged** into `main` at `d7edeaa55fa1affe0a5a9a3832c5a480b92f6a13`. Both the build-scaffold and clean source-recovery workflow checks passed for the PR before merge. Its audit inventory records 131 intermediary class identifiers (860 occurrences), 391 method references, 183 field references, and 39 unique mixin/accessor targets.

The recovered clean inner ZIP has been inventoried and documented under [`migration-reference/`](https://github.com/DissipateIn/Photonics-26.3/tree/main/migration-reference). It contains 142 Java files, 88 shader files, and 27 `.vox` resources. Its SHA-256 is `a0deefd0ca8e3a105c30b8af3b220480652a1b92e1be829cc428c5f3ce94231a`; the outer Actions artifact remains run [#5](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50467211408), artifact ID `17301577042`, expiring 2027-01-02. This archive is a migration reference only and is not part of the active build source set.

## PR #5 and #6 — migration reference and mapping baseline

PR #5, [Document recovered Photonics migration reference and inventory](https://github.com/DissipateIn/Photonics-26.3/pull/5), merged at `fc7e24e4a790bb275f27de265ec95736f6f8cfe2`. PR #6, [Generate 1.21.11-to-Mojang mapping baseline](https://github.com/DissipateIn/Photonics-26.3/pull/6), merged at `216d7a7d6ce96068b0ceceec4e08db91616bfee5`. Both PRs passed the build and source-recovery workflows before merge.

The recovery workflow now produces a verified mapping baseline for the recovered 1.21.11 source. The latest successful mapping artifact is [`photonics-1.21.11-mapping-baseline`](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50469981532), artifact ID `17302592070`, SHA-256 `7dda19f8ac57f34397967abc9bb09a7f9888a79ddc8f9b2ec3d489285307d5cd`, expiring 2027-03-19. It resolves all 460 unique identifiers found in the 142 Java files: 131/131 classes, 190/190 methods, and 139/139 fields. Method/field resolution uses owner and JVM descriptor; the first name-only pass was discarded because it falsely marked overloads ambiguous.

This report is a 1.21.11 source-name baseline only. It does not prove compatibility with 26.3; API, descriptor, behavior, and mixin migration remain required.

## PR #7 — common bootstrap migration

PR #7, [Port Photonics bootstrap to Minecraft 26.3 APIs](https://github.com/DissipateIn/Photonics-26.3/pull/7), merged at `e0ea5b3193f782ada75e2228dac9ff4e0ad19ec1` after both the Java 25 / Gradle build and source-recovery workflow passed. It restores mod-version metadata lookup, config path constants, logging helpers, and status-message routing. The status-message callback is installed from the client source set so the common initializer does not reference client-only Minecraft classes. The 26.3 build compiles both source sets.

The client initializer remains intentionally limited: it does not yet load the configuration, register the debug overlay, initialize the renderer, register Iris/Sodium mixins, or enable voxel passes, ReSTIR GI, temporal/spatial reuse, or denoising. No in-game client launch or shader compilation has been completed.

## Next implementation order

1. **Source integration:** completed as a documented, isolated migration reference; the decompiled source is not included in the active source set.
2. **Mapping/API migration:** the 1.21.11 name baseline is complete (all 460 source identifiers resolved). Next, manually migrate APIs, descriptors, behavior, and mixin targets to 26.3 named classes/signatures.
3. **Core bootstrap and configuration:** common bootstrap and client status-message routing are build-verified; migrate the 36-class configuration/light-definition subsystem next, then the client config watcher and debug overlay.
4. **Iris port:** migrate and validate the 16 Iris-facing mixins/API hooks against Iris 1.12.3, prioritizing enum, framebuffer, program, and pipeline integration.
5. **Sodium port:** migrate and validate the five Sodium-facing hooks against Sodium 0.9.4, including terrain render-pass and voxel routing.
6. **Shader validation:** compile Photonics core shaders and each supported patch family; preserve and test ReSTIR temporal/spatial reuse and denoising.
7. **Runtime verification and release gate:** add a reproducible client smoke-test environment and test loading, reload, enable/disable, voxel passes, GI buffers, and renderer lifecycle. Publish only after build, shader, and client checks pass; preserve Redi2Go attribution and all authorization restrictions.



## PRs #10–20 — configuration, catalog, and client diagnostics

The following milestones are now merged into `main`:

- PR #10: configuration startup loading, default config creation, normalization, and atomic persistence.
- PR #11: typed named color/intensity/radius/falloff definitions and adapter infrastructure.
- PR #13: block selectors and block/tag/NBT predicates migrated to 26.3 APIs.
- PR #15: hierarchical light groups, inherited properties, block-light records, LightList assembly and priority sorting, and provider registration. PR #14 was closed unmerged as a stale/conflicting attempt.
- PR #16: debounced config-file watcher, client-thread reload dispatch, and client-shutdown cleanup.
- PR #18: restored the Photonics 0.3.4 default light catalog. Registry-backed tests pass against the 26.3 build, covering 63 groups, 137 selectors, 108 unique block IDs, and 19 voxelized-block entries. The original duplicate waxed bulb selector was corrected in the port, and `enable_voxelized_blocks` is explicit.
- PR #19: client-only frame-time debug entry and DebugScreenOverlay accessor. It compiles and passes CI; runtime Mixin target validation is still pending.
- PR #20: state-aware LightList lookup using a synthetic LevelReader view. Tests verify default torch selection and reject the unlit default candle for the lit-candle rule.

Current `main` after PR #20 is `82c20292de713a501dca23a56986f2f1fdacfee6`. The config/catalog test gate passes on Java 25 and Gradle 9.8.2. These checks do not replace a Minecraft client launch or shader compilation.

## Updated implementation order

1. **Configuration and light data:** migrated and CI-tested. Remaining work is edge-case coverage and live reload verification.
2. **Renderer lifecycle and GPU resource ownership:** next. Establish render-thread ownership, resize/world-reload teardown, and a backend-aware buffer/image abstraction before enabling any rendering hooks.
3. **Iris 1.12.3 integration:** migrate pipeline hooks against the 26.3 API. Do not reuse the old 1.21.11 constructor injection into CompositeRenderer; the current pipeline constructs distinct begin/prepare/deferred/composite/final renderers and exposes different lifecycle stages.
4. **Sodium 0.9.4 integration:** migrate terrain/chunk hooks against the exact 26.3 release and verify the new chunk render-pass interfaces.
5. **Shader validation:** compile core Photonics shaders and each supported shader-pack patch family; preserve ReSTIR temporal/spatial reuse and denoising.
6. **Runtime verification:** launch a reproducible 26.3 client with Iris and Sodium, verify loading, config reload, shader-pack enable/disable, voxel passes, GI buffers, and complete resource teardown. Publish only after build, shader, and client checks pass.



## PRs #38–40 — traced lights, spatial bins, and registry GPU staging

- PR #38: traced-light collection keyed by BlockPos, block load/unload handling, LightList observation, PBlock emission-color updates, camera-luminance selection, packed light records, and previous/current index mapping.
- PR #39: incremental CPU spatial binning with per-node light caps, unchanged-light index remapping, dirty-region invalidation, clean-node reuse, empty-chunk handling, and negative-offset support. The source recovery workflow now downloads Vineflower 1.12.0 from the official GitHub release and verifies the published SHA-256 digest.
- PR #40: connects LightBinner to LightRegistry, adds optional spatial-bin settings and an Iris-owned registry storage buffer, and stages light records, mapping, and bins together.

## PR #41 — Iris lifecycle registry bootstrap (current branch)

The client renderer lifecycle now initializes and owns BlockRegistry and LightRegistry after backend capability validation. It allocates the PBlock table, light list, index mapping, and spatial-bin buffers through Iris' active backend, connects block registration to the light registry, and disposes the registries with reverse-order lifecycle cleanup.

This is initialization and storage staging only. No WorldRegistry currently feeds live chunk/block changes, no Sodium chunk hooks are connected, and no Iris render/compute pass binds these buffers. The debug overlay still requires an in-game Mixin accessor check. No voxel rendering, shader compilation, ReSTIR GI, temporal/spatial reservoir reuse, or SVGF path is runtime-verified.

## Updated next steps

1. Port WorldRegistry CPU lifecycle and connect block/chunk load, unload, and update callbacks to BlockRegistry and LightRegistry.
2. Connect LightRegistry to live world offsets and the chunk-empty predicate; validate spatial-bin invalidation during camera movement, chunk rebuild, and world transitions.
3. Bind the block table, light list, mapping, and spatial registry buffers to verified Iris begin/deferred/composite/compute phases without taking ownership of Iris resources.
4. Port Sodium 0.9.4 chunk ingestion against exact 26.3 signatures.
5. Port voxel model compilation for vanilla baked models; custom VOX resources are supported, but missing models currently use EMPTY_BLOCK.
6. Compile the voxel/GI shader set, then verify ReSTIR GI, temporal/spatial reuse, and denoising.
7. Launch separate OpenGL and Vulkan clients and verify resource teardown, shader-pack reload, chunk lifecycle, and rendering before release.


## PR #42 — WorldRegistry client chunk ingestion (current branch)

The current branch adds a client-side WorldRegistry that listens to Fabric client chunk load/unload and world unload events. It scans non-air block states into sparse 16³ PChunk sections, resolves and allocates PBlocks, tracks traced lights, and frees block references on section unload. End-of-world tick computes camera-centered spatial offsets, compiles the LightRegistry bins using the live chunk-empty predicate, and stages block/chunk/light/mapping/registry uploads. A public single-block update method is available for a future LevelChunk mixin but is not wired yet.

The registry uses a fixed 4,096-section buffer and skips further sections after capacity is reached, with a one-time warning. Sections without custom VOX models still point to EMPTY_BLOCK because the recovered vanilla baked-model BlockBuilder has not been ported. This branch has not yet been client-launched; Fabric event compatibility, chunk coordinate handling, buffer uploads, and performance remain CI-only until runtime tests are completed.

## Updated next steps

1. Wire single-block state changes through a verified LevelChunk Mixin and test reference-count correctness.
2. Add capacity/eviction policy or a configurable section budget for large render distances.
3. Migrate Sodium 0.9.4 chunk/terrain ingestion and avoid duplicate chunk scans where possible.
4. Bind block, chunk, light, mapping, and spatial-bin buffers to validated Iris render/compute phases.
5. Port vanilla baked-model voxelization and validate custom VOX resource reload.
6. Compile voxel/GI shaders, then validate ReSTIR GI, temporal/spatial reuse, and SVGF.
7. Launch separate OpenGL and Vulkan clients and verify world transitions, chunk updates/unloads, buffer teardown, and shader-pack reload before release.


## PR #43 — LevelChunk single-block updates (current branch)

A client-only `LevelChunkBlockUpdateMixin` injects at the return of Minecraft 26.3 `LevelChunk.setBlockState(BlockPos, BlockState, int)`. When the call reports a successful change and the owning level is a ClientLevel, it forwards the new state to `WorldRegistry.onBlockUpdate`. The mixin is registered in `photonics.client.mixins.json`.

The handler uses the new 26.3 nullable previous-state return contract: a null return means no block-state change and is ignored. Compilation and Mixin metadata validation are required before merge; actual injection application and live chunk updates still require a client launch.


## PR #45 — real-client WorldRegistry regression test (current branch)

The CI client workflow uses the MC-Runtime-Test helper to enter a singleplayer
world and a Photonics client-tick probe enabled by
`-Dphotonics.runtimeTest=true`. The probe chooses an air block in a loaded
section, schedules a diamond-block placement on the integrated server thread,
waits for the clientbound update, verifies the client state, and checks a
monotonic diagnostic counter incremented by `LevelChunkBlockUpdateMixin`.
The workflow requires an explicit pass marker and uploads logs/crash reports.

The workflow installs Mesa llvmpipe and verifies that Xvfb exposes GLX, but
Minecraft/LWJGL still reports `Couldn't find matching GLX visual` when creating
its own OpenGL context. The successful probe therefore validates client boot,
Iris/Sodium mod loading, integrated world creation, block update packets, and
the LevelChunk Mixin only. GPU-backed Iris lifecycle, uploads, shader
compilation, shaderpack rendering, Vulkan, and GI output remain unverified.


## PR #46 — Xorg dummy GLX runtime (current branch)

The cloud client workflow now installs `xserver-xorg-video-dummy` and starts
Xorg with a virtual 1280×720 display, GLX enabled, and Mesa llvmpipe forced.
The runtime launches with `xvfb: false` and uses the Xorg display directly.
This targets the previous mismatch where `glxinfo` succeeded under Xvfb but
Minecraft/LWJGL could not select a matching GLX visual. The runtime client
probe remains enabled and must pass alongside the GLX preflight.


The first Xorg-dummy run confirms Minecraft can reach the LWJGL prelaunch
check; the earlier GLX visual failure is gone. Sodium then rejects the
HeadlessMC-instrumented LWJGL because its detected version string is empty,
although the loaded patch-cache artifact path is explicitly
`org/lwjgl/lwjgl/3.4.3/lwjgl-3.4.3.jar`, matching the required 3.4.3. The CI
profile now uses Sodium's documented `-Dsodium.checks.issue2561=false`
workaround only for this known HeadlessMC version-detection false positive.
This flag is not part of normal user launch instructions.


After bypassing the HeadlessMC LWJGL version-detection false positive, the
Minecraft client reached Photonics initialization and Iris selected the
OpenGL backend. The process then terminated with SIGSEGV in
`libjvm.so: Unsafe_PutFloat` immediately after Sodium's
`MemoryIntrinsics` warning. The workflow now uploads `hs_err_pid*.log` and
tries Java 25 with `-XX:-UseCompactObjectHeaders` to isolate a possible
interaction between compact object headers, Sodium's Unsafe memory writes,
and the HeadlessMC runtime. This is a diagnostic experiment, not a production
JVM recommendation.


To avoid HeadlessMC's patched LWJGL path, the workflow now retains the
action's Xvfb mode but shadows `xvfb-run` with a shim that routes the launch
command to the pre-started Xorg dummy display. This should use the real LWJGL
3.4.3 jars rather than HeadlessMC's patched memory methods. The Sodium version
check bypass and Java compact-header workaround have been removed from the
current test profile. The next CI run must confirm that Sodium's Unsafe
memory operations and Minecraft's GLX context both initialize successfully.


The native-LWJGL run now completes the client runtime probe successfully.
Minecraft still fails to create its OpenGL context with
`Couldn't find matching GLX visual`, but Iris falls back to Vulkan 1.4.318
on Mesa llvmpipe. The runtime log confirms the selected device is llvmpipe
and the integrated-server block update reached the client; the LevelChunk
Mixin diagnostic increased from 4,080 to 6,223. This is a successful
software-Vulkan client simulation, not hardware GPU validation. The workflow
also copies the resolved HeadlessMC log target into the uploaded artifact.


## PR #48 — Iris pipeline activation regression gate (current branch)

The runtime probe now remains in the singleplayer world for up to 20 additional
client ticks after the block-update test. It requires
`PhotonicsRenderer.lifecycle()` to reach `ACTIVE` and verifies that the
allocator plus BlockRegistry, LightRegistry, and WorldRegistry are all
initialized. This will distinguish "Iris created a world pipeline" from
"Photonics' Iris begin-render hook actually initialized its resources". If
the Vulkan pipeline does not call the current IrisRenderingPipeline mixin,
the test will fail and guide a backend-specific lifecycle hook migration.


The first Vulkan lifecycle assertion successfully reached the vanilla pipeline
hook but exposed a real allocation defect: the 8,192-entry PBlock table was
134,283,264 bytes, 65,536 bytes above llvmpipe's 134,217,728-byte
`maxStorageBufferRange`. The allocator now queries the active OpenGL
`GL_MAX_SHADER_STORAGE_BLOCK_SIZE` or Vulkan
`maxStorageBufferRange`, then clamps block-table and chunk-section capacities
to the device limit. A pure capacity helper has unit tests for 128 MiB and
64 MiB device limits. The client runtime test will verify that the adjusted
registries initialize and the lifecycle reaches ACTIVE.
