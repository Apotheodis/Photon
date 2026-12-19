# PBlock and PChunk migration — Minecraft 26.3

This increment connects the CPU schematic model to block/chunk records and the
backend-neutral staging memory manager.

## PBlock

- Owns a fixed record containing block ID, packed emission RGB, and 16³ Morton
  schematic entries.
- Uses `MemoryManager` allocation and priority upload queues.
- Caches compiled schematic data so later emission-color changes and memory
  reallocation do not erase the compiled voxel geometry.
- Packs UNORM8 RGB components with clamping and rounding.
- Computes the absolute block record index from the shared arena offset; slot
  zero remains reserved by the block registry.

## PChunk

- Stores 16³ block pointers and optional four-bit sky-brightness values in a
  Morton-indexed schematic.
- Tracks per-chunk references to each `PBlock`, decrementing old references
  when a voxel is replaced or cleared.
- Resets the optimized schematic before later chunk edits, preserving the raw
  pointer table.
- Rebuilds and optimizes the 16³ CPU table before staging upload.
- Keeps dirty state when edits arrive after a staged snapshot, rather than
  clearing those edits from the upload completion callback.

## Validation

Tests cover block record packing, emission updates preserving schematic data,
block-index reservation, chunk pointer/brightness packing, reference counting,
edits after optimization, and dirty-state behavior during upload.

## Remaining work

This does not implement a GPU `MemoryUploader`, resource reload integration,
block-state-to-schematic compilation, VOX model loading, or world/chunk
registries. The records are CPU/staging-side only; no GPU buffer upload or
voxel ray tracing is active.
