# Recovered source migration inventory

**Baseline:** Photonics 0.3.4 for Minecraft 1.21.11, recovered from the repository JAR by Vineflower 1.12.0.  
**Target:** Minecraft 26.3 / Fabric, Java 25, Fabric Loader 0.20.1, Fabric API 0.170.0+26.3, Iris 1.12.3+mc26.3, Sodium 0.9.4+mc26.3.  
**Status:** analysis only; no recovered source file is active in the 26.3 build.

## Source inventory

| Item | Count |
|---|---:|
| Java source files | 142 |
| Shader source files (`.glsl`, `.fsh`, `.vsh`, `.csh`) | 88 |
| Voxel schematic resources (`.vox`) | 27 |
| Total files in clean inner ZIP | 282 |
| ZIP entries including directories | 340 |
| Mixin configuration entries | 41 |
| Unique mixin/accessor class names | 39 |

## Mapping migration scope

A lexical scan of the 142 Java files found:

| Identifier family | Distinct identifiers | Total occurrences |
|---|---:|---:|
| Intermediary classes (`class_####`) | 131 | 860 |
| Intermediary methods (`method_####`) | 190 | 391 |
| Intermediary fields (`field_####`) | 139 | 183 |

These are token counts, not a guarantee that every token is a Minecraft symbol (some may occur in comments or generated/decompiled text). Do not look for a 26.3 Yarn/intermediary mapping set: Minecraft 26.1+ ships unobfuscated Mojang-named code, and Fabric ended Yarn/intermediary mapping maintenance at 1.21.11. The correct bridge is to resolve the recovered 1.21.11 intermediary identifiers through the final 1.21.11 intermediary/Yarn mapping data (or migrate that 1.21.11 source to official Mojang names with Loom/Ravel), then manually reconcile the resulting named classes, methods, fields, descriptors, and behavior against the 26.3 named game code. This is a cross-version API/mixin migration, not a same-version mapping substitution. Never perform blind global replacements.

### Highest-frequency class identifiers

| Identifier | Occurrences |
|---|---:|
| `class_2246` | 103 |
| `class_2248` | 71 |
| `class_2680` | 59 |
| `class_310` | 56 |
| `class_2338` | 36 |
| `class_2350` | 22 |
| `class_2960` | 20 |
| `class_7923` | 20 |
| `class_2561` | 20 |
| `class_2694` | 16 |

### Highest-frequency method identifiers

| Identifier | Occurrences |
|---|---:|
| `method_1551` | 37 |
| `method_26204` | 13 |
| `method_30163` | 8 |
| `method_9564` | 7 |
| `method_22683` | 7 |
| `method_43470` | 7 |
| `method_8320` | 6 |
| `method_11654` | 6 |
| `method_60655` | 6 |
| `method_60656` | 5 |

### Highest-frequency field identifiers

| Identifier | Occurrences |
|---|---:|
| `field_41175` | 12 |
| `field_1687` | 7 |
| `field_22787` | 5 |
| `field_24360` | 4 |
| `field_10164` | 3 |
| `field_22793` | 3 |
| `field_22789` | 3 |

## Porting order

1. **Bootstrap/config:** `Photonics`, `PhotonicsClient`, config reload/watch thread, Mod Menu integration, metadata and client-only lifecycle.
2. **Minecraft named API migration:** replace intermediary class/method/field references using 26.3 mappings; then compile and fix API signature changes.
3. **Mixin compatibility:** classify all 39 targets and validate injection points against exact Minecraft/Fabric/Iris/Sodium 26.3 classes.
4. **Iris integration:** prioritize `IrisRenderingPipelineMixin`, `ProgramIdMixin`, framebuffer/composite pass hooks, sampler/uniform hooks, and shader-pack accessors.
5. **Sodium integration:** prioritize `SodiumProgramsMixin`, `SodiumProgramsPassMixin`, and `SodiumShaderMixin`; verify terrain-pass routing and voxel/shadow-voxel behavior.
6. **Renderer and shader resources:** migrate `Raytracer`, `RenderDispatcher`, render lifecycle/buffer ownership, then validate ReSTIR reservoir sampling, temporal accumulation, spatial reuse, lighting, and à-trous denoising.
7. **Runtime gate:** client launch, enable/disable, shader reload, world transitions, shader compile logs, GI buffer checks, and renderer teardown.

## Known high-risk areas

- The old source targets Iris 1.10.5-era interfaces; the target is Iris 1.12.3 for 26.3, a substantially changed rendering architecture with Vulkan support.
- The old source directly depends on Sodium terrain render-pass and shader internals; the target is Sodium 0.9.4 for 26.3.
- `ProgramIdMixin` modifies Iris program identifiers using an enum-values shadow/invoker pattern. This is fragile and must be proven against the target Iris build before retaining it.
- The recovered renderer is OpenGL-oriented. Do not assume it works under all 26.3 rendering backends.
- The 88 shader files are not proven to compile against Iris 1.12.3 or the target shader-pack interfaces.
- The recovered archive is decompiler output; inspect unsupported/decompiler-generated branches before migration.

## Validation boundary

The existing CI scaffold proves only that the empty 26.3 project packages and its metadata checks pass. It does not compile this recovered source, launch Minecraft, validate shader programs, or demonstrate ReSTIR GI. Keep the port marked **in progress / not runtime verified** until those gates pass.

## Provenance

- Recovered archive: [Actions run #5](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50467211408)
- Outer artifact SHA-256: `ef7bc1b28ff4da953738fb48557103317a8309e7a17c03dcf295a3ccc5178de4`
- Clean inner ZIP SHA-256: `a0deefd0ca8e3a105c30b8af3b220480652a1b92e1be829cc428c5f3ce94231a`
- Original author/project: Redi2Go — https://github.com/Redi2Go/PhotonicEngine
- Authorization: repository `Port_Authorization.txt`; all attribution and non-commercial restrictions apply.


## Automated baseline generation

The source-recovery workflow now runs `tools/mapping_inventory.py` against the recovered Java tree, then `tools/remap_source_names.py` to create a mechanically renamed 1.21.11 source candidate. It downloads the pinned Fabric Intermediary 1.21.11 Tiny mapping and Mojang's 1.21.11 client ProGuard mappings, verifies both inputs (Git blob hash and Mojang SHA-1), runs the parser unit test, and uploads `photonics-1.21.11-mapping-baseline` with a 90-day retention. The CSV records identifier, occurrence count, Java file paths, mapped Mojang 1.21.11 owner/member names, descriptors, and unresolved/ambiguous state. The workflow also publishes `photonics-1.21.11-named-source`, containing the 142 renamed Java files, 140 unchanged runtime resources, the mapping CSV, and both reports. The latest verified candidate is [Actions run #25](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50471021438), artifact ID `17302912277`, SHA-256 `942631710bf15774723d24de97ad6d55a618f7893032ff05024f55f977e99342`, expires 2027-03-19. A post-transform scan confirms no intermediary identifiers remain in the Java tree. The transformed source is a review baseline only; it is not compiled or included in the active 26.3 source set.

## Verified mapping baseline results

The latest CI mapping artifact resolves all 460 unique intermediary identifiers found in the 142 recovered Java files: 131/131 class IDs, 190/190 method IDs, and 139/139 field IDs. The parser matches method and field entries by owner, official member name, and JVM descriptor; it normalizes package-qualified official class names and resolves Mojang ProGuard types before descriptor comparison. The mapping CSV includes source paths and occurrence counts. Artifact: [workflow run #16](https://github.com/DissipateIn/Photonics-26.3/actions/runs/50469981532), artifact ID `17302592070`, SHA-256 `7dda19f8ac57f34397967abc9bb09a7f9888a79ddc8f9b2ec3d489285307d5cd`, expires 2027-03-19.

These are names for the 1.21.11 baseline, not evidence that the methods remain present or behave the same in 26.3.

## Mapping transition facts

- Fabric's official mapping migration guide states that 26.1 and later use unobfuscated Minecraft names and require migration from Yarn to Mojang mappings: https://docs.fabricmc.net/develop/porting/mappings/.
- Fabric's 26.3 development guidance describes the new unobfuscated game names and current Loom/Gradle baseline: https://fabricmc.net/2026/09/15/263.html.
- The final Yarn branch for the source baseline is `1.21.11`: https://github.com/FabricMC/yarn/tree/1.21.11.
- Loom's mapping migration is only a starting aid. Mixin selectors, descriptors, changed methods, removed APIs, Iris/Sodium integration points, and rendering semantics still require manual review and compilation against 26.3.
