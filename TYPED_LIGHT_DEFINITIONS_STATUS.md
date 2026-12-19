# Typed light definitions — phase 2

**Status:** implementation and automated tests added in the port/typed-light-definitions branch; pending CI.

## Implemented

- Generic named-variable references using the original *name JSON syntax.
- Revision-aware lazy resolution against the active configuration.
- Typed color, intensity, radius, and falloff values and Gson adapters.
- Hex RGB and rgb(r, g, b) color parsing, with normalized channel validation.
- Typed LightDefines maps and configuration-owner binding on each successful reload.
- Unit tests for named references, typed numeric values, RGB parsing, and missing references.

## Added in the current phase

- Block selector JSON adapters, including `*name` references and explicit priority overrides.
- 26.3 `BlockStateParser` integration using named record accessors (`blockState()`, `properties()`, `tag()`, `vagueProperties()`, `nbt()`).
- Basic block predicates, state-property predicates, tag predicates, and block-entity NBT matching.
- Registry-backed block identifier serialization/deserialization.
- Unit coverage for plain, prioritized, and variable block selectors.

## Remaining

- Hierarchical LightGroup parsing and inheritance.
- Block-state, tag, and NBT predicate parsing against the 26.3 BlockStateParser API.
- Priority handling, LightList construction, provider listeners, observers, and config file watching.
- Restoring the original complete default light catalog after the above semantics are in place.

No block lights are registered and no renderer is activated by this phase.
