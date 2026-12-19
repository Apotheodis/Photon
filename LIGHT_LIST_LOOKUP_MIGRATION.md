# LightList state lookup migration

The original renderer uses `LightList.getDefault(block)` to select a handheld light from an item and uses position-based lookup during world rendering. The 26.3 port now restores the state-aware lookup path without binding common configuration code to the client singleton.

- `LightList.get(BlockState, LevelReader)` evaluates a supplied state at a synthetic position.
- `LightList.getDefault(Block, LevelReader)` evaluates the block's default state.
- `BlockStateLevelReader` presents the requested state while delegating registry/world services to the caller's real level.
- Property predicates remain active, so unlit default candles do not incorrectly resolve to the lit-candle light definition.
- A registry-backed test checks that a default torch resolves and an unlit default candle does not.

The caller must supply a valid level context. Renderer integration is not yet active, and this addition does not prove in-game handheld-light rendering.
