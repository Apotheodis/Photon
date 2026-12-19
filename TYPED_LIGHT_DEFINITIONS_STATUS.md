# Typed configuration and light catalog — migration status

**Target:** Minecraft 26.3 / Fabric  
**Status:** configuration and light-data migration implemented; Java 25 / Gradle CI and registry-backed tests pass.

## Implemented and merged

- Generic named-variable references using the original `*name` JSON syntax.
- Revision-aware lazy resolution for color, intensity, radius, and falloff definitions.
- RGB color parsing and typed Gson adapters.
- Block selector adapters, including named references and priority overrides.
- Minecraft 26.3 block-state, tag, property, and block-entity NBT predicates.
- Hierarchical `LightGroup` deserialization, inherited values, and nested overrides.
- `BlockLightInfo` attenuation, luminance, and GPU vector packing data.
- `LightList` construction, priority sorting, and state-aware lookup.
- `BlockStateLevelReader` to evaluate a supplied state without replacing the caller's world context.
- Light-provider registration/removal and configuration observers.
- Atomic configuration saves and a debounced file watcher; reload work is dispatched to the client thread and the watcher is stopped on client shutdown.
- Restored Photonics 0.3.4 default catalog from the recovered 1.21.11 resource.

## Default catalog validation

The catalog contains 63 hierarchical groups, 137 block selectors, 108 unique block identifiers, and 19 voxelized-block entries. The duplicate waxed copper-bulb selector in the original oxidized group was corrected in the port; the recovered source archive remains unchanged.

The JUnit test initializes Minecraft's 26.3 registry metadata, deserializes the default resource through the migrated adapters, expands all groups, and builds a non-empty light list. It also verifies that a default torch resolves and an unlit default candle does not match the lit-candle predicate. The test passes in CI.

This validates configuration parsing, registry references, block-state predicates, and data lookup at test level. It does not prove in-game light rendering.

## Remaining configuration work

- Add more coverage for inheritance precedence, nested overrides, priority ordering, and invalid-config rollback.
- Restore/compare the complete config schema and any optional Mod Menu settings from the source.
- Verify file reload and watcher shutdown in a launched client.

## Next renderer phases

- Port renderer lifecycle and GPU-resource ownership.
- Replace or isolate OpenGL-only memory/image wrappers for Iris 1.12.3's backend model.
- Migrate Iris 1.12.3 and Sodium 0.9.4 hooks against exact 26.3 signatures.
- Compile shader programs and verify ReSTIR GI, temporal/spatial reuse, and denoising.
- Launch a 26.3 client and test config reload, shader-pack enable/disable, voxel passes, GI buffers, and renderer teardown.

No functional 26.3 rendering or release claim is made until the runtime and shader gates pass.
