# Renderer registry bootstrap — Minecraft 26.3

The Iris pipeline lifecycle now creates and owns the migrated block and light
registries after backend capability validation.

## Pipeline initialization

1. Probe Iris' active OpenGL/Vulkan backend.
2. Begin and activate a new `RendererLifecycle` generation.
3. Create an `IrisGpuResourceAllocator` for Photonics-owned resources.
4. Create `LightRegistry` with 4,096 light slots and optional spatial bins
   (16 lights/node, 8-block node size, 512-block world grid).
5. Allocate the 8,192-slot PBlock table and create `BlockRegistry`.
6. Connect BlockRegistry's block-state registration callback to LightRegistry.

All registries and staging managers are lifecycle-owned. Shutdown closes
BlockRegistry first, then LightRegistry, then their CPU staging arenas and GPU
buffers in reverse ownership order. Failed initialization uses the lifecycle's
failure cleanup path.

## Current boundary

This initializes registry objects and allocates their private storage buffers.
It does not yet create a WorldRegistry, process chunk load/unload callbacks,
compile bins from live chunk offsets, or bind any of the buffers to Iris
render/compute passes. No voxel geometry or GI is rendered.

The next implementation step is world/chunk lifecycle ingestion. Shader-pass
binding and live OpenGL/Vulkan tests remain separate gates.
