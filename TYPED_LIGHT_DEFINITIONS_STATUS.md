# Typed configuration and light catalog — migration status

**Target:** Minecraft 26.3 / Fabric  
**Status:** source migration implemented; default catalog compatibility test pending CI.

## Implemented and merged

- Generic named-variable references using the original `*name` JSON syntax.
- Revision-aware lazy resolution for color, intensity, radius, and falloff definitions.
- RGB color parsing and typed Gson adapters.
- Block selector adapters, including named references and priority overrides.
- Minecraft 26.3 block-state, tag, property, and block-entity NBT predicates.
- Hierarchical `LightGroup` deserialization, inherited values, and nested overrides.
- `BlockLightInfo` attenuation, luminance, and GPU vector packing data.
- `LightList` construction and priority sorting.
- Light-provider registration/removal and configuration observers.
- Atomic configuration saves and a debounced file watcher; reload work is dispatched to the client thread and the watcher is stopped on client shutdown.

## Default catalog restoration

The full Photonics 0.3.4 default catalog from the recovered 1.21.11 JAR has been restored as the default resource. It contains 63 hierarchical groups, 137 block selectors, 108 unique block identifiers, and 19 voxelized-block entries. All named references in the catalog resolve against the migrated definitions.

One duplicated waxed copper-bulb selector in the source catalog was corrected from the weathered bulb identifier to the oxidized bulb identifier. The source archive remains unchanged; this is a port-side correction.

A new JUnit compatibility test bootstraps the 26.3 block registry, deserializes the resource through the same adapters used by configuration loading, expands every group, and verifies a non-empty light list and broad block coverage. Passing this test validates registry names and block-state predicates at the test level; it does not prove in-game light rendering.

## Remaining

- Validate the default catalog test against the 26.3 registry in CI.
- Add coverage for inheritance precedence, nested overrides, priority ordering, and invalid-config rollback.
- Restore/compare the complete config schema and any optional Mod Menu settings from the source.
- Port the client debug overlay and renderer lifecycle.
- Migrate and validate Iris 1.12.3 and Sodium 0.9.4 hooks.
- Compile shader programs and verify ReSTIR GI, temporal/spatial reuse, and denoising.
- Launch a 26.3 client and test config reload, shader-pack enable/disable, voxel passes, GI buffers, and renderer teardown.

No functional 26.3 compatibility or rendering claim is made until the runtime and shader gates pass.
