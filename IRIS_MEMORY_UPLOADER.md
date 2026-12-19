# Iris storage-buffer upload adapter — Minecraft 26.3

This increment connects the backend-neutral CPU memory arena to Iris'
RenderPearl storage-buffer API.

## Implemented

- `IrisMemoryUploader` validates render-thread execution and absolute byte
  ranges, then writes a staging region with
  `RenderSystem.getDevice().createCommandEncoder().writeToBuffer(...)`.
- The write targets `GpuBuffer.slice(offset, length)`, preserving the arena's
  absolute offsets. This uses the same RenderPearl command-encoder path used by
  Iris' OpenGL backend and remains backend-neutral at the API boundary.
- `IrisMemoryManager` couples one CPU staging arena to one Iris storage buffer.
- `IrisGpuResourceAllocator.createMemoryManager` registers both the GPU buffer
  and the CPU manager with the renderer lifecycle. Reverse-order cleanup closes
  the CPU arena before the GPU buffer.

## Ownership

The Iris GPU buffer is owned by `RendererLifecycle`; `IrisMemoryManager`
owns only the CPU staging arena. Closing the CPU arena with live allocations
fails, surfacing missed PBlock/PChunk cleanup instead of silently discarding
regions.

## Validation boundary

Unit tests cover offset writes through an injected writer, range validation,
render-thread enforcement, and CPU arena shutdown. The native command encoder
path has not yet been exercised in a launched Minecraft client on OpenGL or
Vulkan. This adapter does not create the WorldRegistry or upload any live
Photonics block/chunk data yet.
