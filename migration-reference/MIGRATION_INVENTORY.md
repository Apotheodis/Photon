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

These are token counts, not a guarantee that every token is a Minecraft symbol (some may occur in comments or generated/decompiled text). Resolve references against the exact 26.3 named game jar/mappings and compiler diagnostics; do not perform blind global substitutions.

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
