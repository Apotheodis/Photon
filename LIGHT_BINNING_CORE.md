# Incremental spatial light binning core — Minecraft 26.3

This increment ports the CPU-side spatial binning algorithm used to select
nearby traced lights for each voxel-rendering node.

## Data layout

Each node owns one integer count followed by up to
`maxLightsPerNode` light indices. Nodes are flattened in Y/Z/X order to match
the recovered shader data layout. The CPU-side count stores a high-bit clean
flag; the GPU buffer receives the count without that flag.

## Incremental reuse

- `remapLights` maps unchanged light indices from the previous list to the
  current list.
- Changed, added, and removed lights invalidate nodes within the larger of the
  old/new influence radii.
- `compile` reuses clean nodes by remapping their cached light indices.
- Dirty nodes recompute the nearest/highest-luminance light set at the node
  center, capped at `maxLightsPerNode`.
- Empty chunks clear their node counts.
- Negative world offsets use floor-based coordinate conversion.

## Correctness fixes

- Radius-to-node conversion uses `nodeSize`, not `nodeCount`.
- Node bounds are checked without allowing the final node's list to spill into
  the next region.
- Reuse is rejected if any cached light no longer maps to a valid current
  index.
- Candidate priority compares each light using its own attenuation and color.

## Validation and limits

Unit tests cover initial compilation, clean-node reuse, changed-light
invalidation, empty chunks, and negative offsets. This is a standalone CPU
algorithm. LightRegistry does not yet call it, and its output is not yet bound
to a shader pass. Full-world stress testing and in-game GPU validation remain
outstanding.
