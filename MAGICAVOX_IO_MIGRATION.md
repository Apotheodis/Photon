# MagicaVoxel VOX format I/O migration — Minecraft 26.3

This increment ports the VOX chunk model, reader, and writer used by Photonics'
block schematic cache.

## Implemented

- Little-endian, bounds-checked input and output cursors.
- VOX root/chunk parsing for `MAIN`, `SIZE`, `XYZI`, and `RGBA`.
- Safe skipping of known optional and unknown chunk payloads.
- Default palette fallback when an `RGBA` chunk is absent.
- Conversion of VOX palette indices to Photonics packed RGBA schematic entries.
- VOX export from raw/uninitialized Photonics schematics.
- Exact packed-color palette deduplication and nearest-color fallback after the
  255 usable palette indices are exhausted.

## Correctness and safety

- Truncated input, invalid chunk lengths, malformed voxel counts, out-of-range
  coordinates, and invalid palette indices fail with explicit exceptions.
- Palette and voxel accessors validate their bounds.
- Export rejects already-initialized/optimized schematics rather than silently
  producing an empty file.
- Palette color arrays are deduplicated by packed integer value, avoiding the
  original `float[]` identity-key bug that treated equal colors as distinct.
- VOX-to-Schematic conversion currently requires cubic power-of-two dimensions
  up to 32, matching Photonics' Morton/air-entry data layout.

## Not yet integrated

The parser is not yet connected to BlockRegistry resource reload or the
block-model cache. Multi-model VOX `PACK` scenes and scene graph transforms
(`nTRN`, `nGRP`, `nSHP`) are skipped; the first SIZE/XYZI model is used.
No GPU upload or voxel rendering is active.
