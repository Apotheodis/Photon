# BlockRegistry migration — Minecraft 26.3

This increment adds a client-side block-state cache backed by the migrated
PBlock/PChunk records, VOX reader, CPU memory arena, and Iris upload adapter.

## Implemented

- Register a Fabric client-resource reload listener for Photonics block models.
- Cache normalized `BlockState -> PBlock` entries and notify an optional
  registration callback for the future LightRegistry.
- Reserve block-table slot zero and enforce the 13-bit non-zero block index
  range (1–8191).
- Reclaim unused block records before reporting a full table.
- Load per-state `.vox` schematics and one-level `.alias` transforms from the
  default resource namespace.
- Initialize and optimize VOX schematics asynchronously, applying completed
  models only when the resource-reload generation is still current.
- Provide stable block-state encode/decode helpers and normalize note-block
  states while excluding vanilla-rendered fluids, signs, banners, heads, and
  special blocks unless the caller opts into voxelizing them.
- Close the registry only after all chunk references are released.

## Important limitation

The old OpenGL `BlockBuilder` that captures arbitrary vanilla baked models is
not ported. If a block has no custom VOX or alias resource, it currently uses
the empty schematic. This is deliberate: silently treating a missing model as
a successfully voxelized model would produce incorrect geometry.

The resource listener is inert after registry close. The owning world/render
controller must close PChunk references before closing this registry and must
call `upload()` on the render thread.

## Validation boundary

The block-state key codec has registry-backed unit tests. The BlockRegistry
resource reload, async model application, memory-table pressure, and Iris GPU
uploads still require an actual Minecraft 26.3 client test.
