# CPU staging memory arena migration — Minecraft 26.3

This increment separates Photonics' memory ownership model from the old
OpenGL-specific `GlMemoryManager`.

## Added contracts

- `MemoryOwner`: allocates, updates, frees, and receives completion callbacks.
- `MemoryRegion`: bounded byte-buffer slice with absolute arena offsets and
  explicit allocation state.
- `MemoryManager`: allocation, child-region allocation, upload queue, free,
  and lifecycle contract.
- `MemoryUploader`: backend adapter callback for uploading a region at its
  absolute byte offset.
- `CpuMemoryManager`: direct-buffer staging arena with exact-size reuse,
  nested sub-arenas, priority-first uploads, bounded upload batches, and retry
  after upload failure.
- `SimpleMemoryOwner`: fixed-size allocation owner.

## Ownership and threading

The CPU arena does not create GPU objects and does not call OpenGL. A future
Iris adapter must implement `MemoryUploader` using the active RenderBackend
and must invoke uploads on the render thread. Iris owns its backend objects;
Photonics owns only the buffers and image resources it creates.

Child arenas reserve a parent region and return it only after all child
allocations are freed. Closing an arena with live allocations is rejected.
Regions cannot be freed by a different arena or freed twice.

## Validation

JUnit tests cover allocation/reuse, child-arena lifetime, priority ordering,
upload batching, retry after failure, foreign/double frees, and close-time leak
detection. This is staging-memory infrastructure only; it does not upload to
Iris yet and is not connected to PBlock/PChunk or the world registry.
