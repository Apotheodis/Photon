# Traced-light registry core migration — Minecraft 26.3

This increment ports the first CPU/GPU staging layer of Photonics' LightRegistry.

## Implemented

- Immutable-position `LightInstance` snapshots with stable block-position keys,
  source block IDs, light definitions, and current list indices.
- Client-side traced-light collection keyed by packed BlockPos.
- Block load/unload handling, light predicate evaluation, and neighbor occlusion
  checks using each neighbor's actual position.
- LightList config observation and PBlock emission-color updates.
- BlockRegistry registration callback integration.
- Max-light selection by luminance at the camera, packed 3×vec4 light records,
  previous-to-current light index mapping, and Iris storage-buffer staging.
- Explicit render-thread enforcement remains in the Iris uploader.

## Deliberate limitations

This is not the full recovered LightRegistry yet. Spatial light binning,
incremental dirty-node reuse, shader-pack `ph_lights.json` providers, and
world/chunk ingestion callbacks are not implemented. The current class only
collects and packs the bounded global traced-light list. It is not yet
instantiated by a world/render controller.

The Iris command-encoder upload path still needs an actual client launch on
OpenGL and Vulkan. No light is yet consumed by a Photonics ray-tracing pass.
