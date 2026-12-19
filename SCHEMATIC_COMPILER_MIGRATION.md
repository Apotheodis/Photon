# Schematic and air-entry compiler migration — Minecraft 26.3

This increment ports the CPU-side Morton-ordered schematic format used by the
Photonics voxel traversal data structure.

## Ported

- `AirEntry`: 5-bit-per-axis start/end bounds packed into a 32-bit integer.
- `Schematic`: cubic power-of-two block data, Morton indexing, initialization,
  reset, transform, rotation hash, and GPU-ready packed data access.
- `SchematicAlgorithms`: block/air encoding, boundary occlusion checks, and
  greedy air-region merging.

## Correctness fixes

1. **Origin air entry:** the valid region `(0,0,0)-(1,1,1)` encodes to integer
   zero. The old helper treated zero as block data, so the origin air voxel was
   skipped by the optimizer. Air entries are now non-negative values except the
   explicit `Integer.MAX_VALUE` out-of-bounds sentinel; solid block data remains
   negative, matching the recovered ray-tracing shader's sign test.
2. **Reset semantics:** initialization now keeps a raw source-data copy.
   `reset()` restores it before re-encoding, avoiding repeated negation/re-encoding
   on later chunk rebuilds.
3. **Morton bounds:** dimensions must be equal powers of two no larger than 32;
   the bit-interleaving layout cannot correctly represent unequal dimensions.
4. **Optimization races:** the old implementation launched independent X-slice
   optimizers that read and modified neighboring slices concurrently. The port
   uses deterministic sequential merging, optionally dispatched asynchronously
   as one task.
5. **Boundary checks:** occlusion detection recognizes the zero-valued origin
   air entry on all six boundaries.

## Deliberately not ported

The recovered `cullInside()` routine has no callers in the recovered source and
its flood-fill logic checks for raw zero after initialization has already
replaced zero with packed air entries. Its output marker also lacks a defined
shader-side sentinel. It is excluded until the shader data contract can be
changed and tested together.

## Validation boundary

Unit tests cover the zero-valued origin entry, maximum packed bounds, solid-data
signs, initialization, optimization, reset/reinitialization, asynchronous
completion, boundary occlusion, Morton dimension constraints, and out-of-bounds
behavior. This does not yet port the schematic exporter, VOX loader, block
registry, chunk registry, or GPU upload path. No voxel ray-tracing pass is active.
