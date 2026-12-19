# Voxel world CPU data model migration — Minecraft 26.3

This increment ports the CPU-side coordinate and light-record types recovered from
Photonics 0.3.4 for Minecraft 1.21.11 into the 26.3 source tree.

## Included types

- `PBlockPos`, `PChunkPos`, and `LightNodePos` provide mutable block, chunk,
  and light-grid coordinates.
- `LightInstance` represents a resolved block-light instance and its assigned
  GPU-list index.
- `LightInvalidation` records the before/after light definition at a changed
  position.
- `TracedLightPosition` holds the block identifier and matching light definition.

## Correctness changes

- Negative world coordinates use `Math.floorDiv` for block-to-chunk and
  block-to-light-node conversion. Java integer division truncates toward zero,
  which misclassifies positions just below a negative chunk/node boundary.
- Light-node-to-block conversion uses exact multiply/add operations and reports
  integer overflow instead of silently wrapping.
- Light-instance positions and invalidation coordinates are copied at API
  boundaries so callers cannot mutate stored keys by changing an input vector.

## Not yet ported

These records are not connected to a world registry, chunk ingestion, block
schematic compiler, memory manager, or GPU upload queue. `PBlock`, `PChunk`,
`BlockRegistry`, `LightRegistry`, and `WorldRegistry` still depend on the
legacy schematic and OpenGL memory ownership model and remain separate migration
work. No voxelization or ray-tracing pass is active.
