# WorldRegistry chunk ingestion — Minecraft 26.3

The client now has a sparse world-section registry that connects vanilla client
chunk lifecycle events to the migrated block and light registries.

## Chunk lifecycle

- Registers Fabric client chunk load/unload events and detects world transitions at end-of-client tick.
- Stores each non-empty 16×16×16 vertical chunk section as one `PChunk`.
- Scans non-air block states, resolves their PBlock, allocates block-table
  entries, stores sky brightness, and feeds block positions into LightRegistry.
- Releases PBlock reference counts and PChunk storage on section/chunk unload.
- Wires `onBlockUpdate` through a client-only `LevelChunk.setBlockState`
  Mixin after successful block-state changes.
- Uses a bounded 4,096-section GPU table and skips additional sections with a
  one-time warning when capacity is exhausted.

## Frame/tick staging

At end-of-client tick, the registry:
1. centers the 512-block spatial grid around the active camera, aligned to the
   8-block node size;
2. compiles LightRegistry using current/previous offsets and a chunk-empty
   predicate derived from the loaded PChunk cache;
3. uploads changed PBlock records, PChunk section data, light records, index
   mappings, and spatial bins through the Iris memory managers.

## Important limitations

This is initial ingestion, not a complete renderer. The LevelChunk Mixin still
needs a launched-client validation, Sodium's chunk renderer is not integrated,
and no Photonics render or compute pass binds the buffers. Sections without custom VOX/alias schematics
still use EMPTY_BLOCK because vanilla baked-model voxelization is not ported.
The fixed 4,096-section capacity can omit sections in unusually dense/high
render-distance worlds.

No in-game chunk correctness, GPU upload, voxel rendering, ReSTIR GI, or SVGF
test has been completed. The client launch and shader-pass binding remain
mandatory verification gates.
