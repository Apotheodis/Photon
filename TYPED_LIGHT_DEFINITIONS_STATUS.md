# Typed light definitions — phase 2

**Status:** implementation and automated tests added in the port/typed-light-definitions branch; pending CI.

## Implemented

- Generic named-variable references using the original *name JSON syntax.
- Revision-aware lazy resolution against the active configuration.
- Typed color, intensity, radius, and falloff values and Gson adapters.
- Hex RGB and rgb(r, g, b) color parsing, with normalized channel validation.
- Typed LightDefines maps and configuration-owner binding on each successful reload.
- Unit tests for named references, typed numeric values, RGB parsing, and missing references.

## Added block predicate migration

- Block selector JSON adapters, including named references and priority overrides.
- Minecraft 26.3 BlockStateParser integration using named record accessors and HolderSet values.
- Basic block, state-property, tag, and block-entity NBT predicate models.
- Registry-backed block identifier serialization and deserialization.
- Unit coverage for plain, prioritized, and variable block selectors.

## Added hierarchical group and light-list assembly

- Typed LightGroup deserialization with nested overrides and inherited values.
- LightList construction and priority sorting.
- BlockLightInfo attenuation/color packing and block-entity predicate evaluation.
- LightsProvider registration/removal and change-listener callbacks.
- Config observers that publish changed values after a reload or explicit change.

## Remaining

- Block-state, tag, and NBT predicate parsing against the 26.3 BlockStateParser API.
- Client-side config file watching and full default light-catalog restoration.
- Restoring the original complete default light catalog after the above semantics are in place.

No block lights are registered and no renderer is activated by this phase.
