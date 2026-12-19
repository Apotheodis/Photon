# LightRegistry spatial-bin integration — Minecraft 26.3

The optional `LightBinningSettings` constructor path now connects the CPU
`LightBinner` to the LightRegistry's Iris-owned GPU buffers.

## Buffer layout and ownership

- Light records: 12 floats (three vec4 values) per light.
- Previous-to-current mapping: one 32-bit integer per maximum light slot.
- Spatial registry: one 32-bit count plus up to `maxLightsPerNode` indices per
  node, flattened in Y/Z/X order.
- All three buffers are created through `IrisGpuResourceAllocator`; CPU staging
  arenas are lifecycle-owned and uploaded through the Iris command encoder.
- `lightsBuffer()`, `mappingBuffer()`, and `registryBuffer()` expose the
  backend buffer handles for a future Photonics render pass.

## Compilation flow

The new `compileRegistry` overload accepts current/previous world offsets and
a chunk-empty predicate. It:
1. selects and indexes the bounded light list;
2. remaps unchanged lights and invalidates affected bin regions;
3. compiles or reuses spatial nodes;
4. queues the light, mapping, and registry buffers for upload.

The original overload remains available and uses a zero offset with no empty
chunks. Spatial binning is opt-in through `LightBinningSettings`.

## Remaining integration

No WorldRegistry currently supplies the real offsets or chunk-empty predicate,
and no Photonics shader pass binds these GPU buffers yet. The next phase is
world/chunk lifecycle integration, followed by shader-pass binding and runtime
validation on both Iris backends.
