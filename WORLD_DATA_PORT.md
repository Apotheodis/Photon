# CPU block and chunk world-data port

This increment ports Photonics' CPU-side world data records to the backend-neutral
memory-owner contracts.

## PBlock

Each block record is 4,104 bytes: a 32-bit block identifier, a packed 24-bit
emission color, and 4,096 bytes of 16³ Morton-ordered schematic data. The
compiled schematic is snapshotted into the block record so subsequent metadata
updates do not erase it. Uploads are queued at priority.

## PChunk

Each chunk owns a 16³ Morton-ordered integer table. Non-air entries encode a
13-bit non-zero block-record index and optional 4-bit sky brightness; the
schematic initialization step converts those references to the signed shader
representation. Reference counts are tracked per block and decremented when
voxel entries change or all block references are released.

## Lifecycle safeguards

- A block must have a live, correctly aligned memory record before insertion.
- Block indices must fit the non-zero 13-bit chunk field.
- Sky brightness is either omitted (-1) or in [0, 15].
- Releasing chunk block references clears the raw voxel table and marks the
  chunk dirty, preventing stale GPU pointers from being re-staged.
- Updates require allocated staging memory.

## Validation boundary

Unit tests cover record packing, emission color updates, block-reference
accounting, edits after optimization, and upload completion ordering. This
remains CPU-side staging logic: Minecraft world capture, chunk lifecycle hooks,
Iris storage-buffer upload, and the voxel ray-tracing dispatch are not wired
yet.
