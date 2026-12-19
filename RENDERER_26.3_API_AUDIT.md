# Renderer and GPU API migration audit — Minecraft 26.3

**Snapshot date:** 2026-12-19  
**Target stack:** Minecraft 26.3, Iris 1.12.3, Sodium 0.9.4, Java 25.

## Iris 1.12.3 pipeline findings

Iris 1.12.3 for 26.3 includes a major backend rewrite with Vulkan support. The source for the 26.3 branch shows a RenderPearl-oriented GPU abstraction alongside OpenGL-specific support code. Photonics' recovered 1.21.11 renderer is heavily coupled to raw OpenGL texture IDs, image bindings, framebuffer objects, SSBOs, and Iris internals; these assumptions must be separated from the renderer's data model.

Relevant source references:
- [Iris 1.12.3 for 26.3 release](https://modrinth.com/mod/iris/version/fvZhQOqk)
- [IrisRenderingPipeline — 26.3 branch](https://github.com/IrisShaders/Iris/blob/26.3-new/common/src/main/java/net/irisshaders/iris/pipeline/IrisRenderingPipeline.java)
- [CompositeRenderer — 26.3 branch](https://github.com/IrisShaders/Iris/blob/26.3-new/common/src/main/java/net/irisshaders/iris/pipeline/CompositeRenderer.java)
- [IrisRenderSystem — 26.3 branch](https://github.com/IrisShaders/Iris/blob/26.3-new/common/src/main/java/net/irisshaders/iris/gl/IrisRenderSystem.java)

The current Iris pipeline exposes these lifecycle points:
- `beginLevelRendering()`: prepares pipelines, updates frame state, resizes render targets, clears targets, and executes begin/prepare renderers.
- `renderShadows(...)`: executes shadow and prepare passes.
- `beginHand()`: captures center depth and pre-hand depth.
- `beginTranslucents()`: copies pre-translucent depth and runs the deferred renderer.
- `finalizeLevelRendering()`: runs composite and final-pass renderers.
- `finalizeGameRendering()`: applies color-space processing.
- `destroy()`: destroys renderer passes, textures, samplers, render targets, shadow resources, and storage buffers.

The pipeline owns distinct begin, prepare, deferred, composite, and final-pass renderer objects. The current CompositeRenderer constructor receives the pipeline, composite pass, pack directives, ProgramSource and ComputeSource arrays, RenderTargets, ShaderStorageBufferHolder, TextureAccess resources, frame notifier, center-depth sampler, buffer flipper, shadow-target supplier, and custom texture/image/uniform state. It creates and owns its pass objects and their GPU programs.

**Migration consequence:** the old Photonics mixin that injects at an older CompositeRenderer constructor/factory point is not a safe port. The new integration must use validated lifecycle injection points or a supported extension surface. Photonics must not replace Iris-owned pass objects or destroy resources it does not own.

## Photonics renderer constraints

The recovered Photonics 1.21.11 renderer includes:
- `WorldRegistry`, `BlockRegistry`, `LightRegistry`, and `WorldCompilerThread` for chunk/block/light collection.
- `GlMemoryManager` and raw SSBO-backed `MemoryRegion` allocations.
- OpenGL image/texture wrappers, including integer atomic images used by voxel/GI passes.
- `RenderDispatcher` and `Raytracer` tied to Iris pipeline and render-state internals.

These are not yet part of the active 26.3 source set. The port must separate CPU-side chunk/light data from GPU allocation and dispatch. Resource ownership must be explicit across world changes, screen resize, shader-pack reload, Iris pipeline destruction, and client shutdown.

## Recommended implementation sequence

1. **Lifecycle controller:** a client-side state machine with explicit states (inactive, initializing, active, disposing, failed), render-thread assertions, idempotent close, and generation IDs to reject stale async uploads.
2. **Backend contract:** define capabilities for storage buffers, storage images/atomic operations, compute dispatch, barriers, and texture views. Detect OpenGL vs Vulkan through Iris' backend abstraction. Do not silently run OpenGL-only code on Vulkan.
3. **Buffer allocator:** port the CPU-side `MemoryManager` contract first, then implement an OpenGL path and a RenderPearl-compatible buffer path; validate bounds, alignment, upload completion, and disposal.
4. **Image/texture allocator:** port the integer voxel and GI images with explicit formats, usages, views, and barriers. Preserve atomic semantics; reject unsupported formats before enabling the renderer.
5. **Iris hook integration:** attach Photonics work at verified pipeline phases and register cleanup with the pipeline lifecycle. Never take ownership of Iris render targets or pass objects.
6. **Sodium chunk ingestion:** migrate the 26.3 chunk/terrain hooks only after the CPU-side registry and backend upload contracts are testable.
7. **Runtime gate:** test both supported graphics backends separately, or explicitly disable Photonics with a clear diagnostic on an unsupported backend. Compile shaders and verify resource teardown before enabling ReSTIR GI.

## Sodium 0.9.4 baseline

The project pins the Fabric 26.3 build of Sodium 0.9.4. Its 26.3 release notes are a follow-up to 0.9.3 with bug fixes; they do not guarantee compatibility for third-party internal mixins. Every recovered Sodium mixin target must be checked against the exact 26.3 artifact.

- [Sodium 0.9.4 for Fabric 26.3](https://modrinth.com/mod/sodium/version/WpLMZKBh)
- [Sodium 0.9.4 release notes](https://github.com/CaffeineMC/sodium/releases)

## Lifecycle foundation implemented

The first backend-neutral lifecycle controller is now in the active source tree at
`src/main/java/at/redi2go/photonics/client/render/RendererLifecycle.java`.

It provides:
- Explicit inactive, initializing, active, disposing, and failed states.
- A render-thread guard supplied by the future Iris/backend adapter.
- A capability gate for storage buffers, storage images, atomic image operations,
  compute dispatch, and memory barriers.
- Reverse-order ownership and cleanup of Photonics-owned resources.
- Generation IDs to invalidate stale asynchronous work after failure or teardown.
- Idempotent cleanup, with continued disposal and aggregated failures when one
  resource close operation throws.

JUnit coverage verifies state transitions, thread enforcement, unsupported
capabilities, generation invalidation, reverse-order cleanup, and cleanup failure
handling.

**This is a lifecycle primitive only.** It does not query Iris for the active
backend, create GPU resources, attach to a pipeline, or activate rendering. No
OpenGL/Vulkan capability adapter is implemented yet. The capability record is
input supplied by a future verified adapter; it must not be populated by guesses.

## Iris GPU resource allocation adapter

The next source increment adds `IrisGpuResourceAllocator` in the client source set. It accepts the active Iris `RenderBackend` and the lifecycle controller, and allocates only Photonics-owned storage images and storage buffers through:
- `RenderBackend.createImage(..., storage=true)`
- `RenderBackend.createStorageBuffer(...)`

The allocator validates names, dimensions, sizes, and initial-data bounds before allocating. It registers every successful allocation with the lifecycle controller, so teardown closes resources in reverse creation order. If a backend allocation fails, the current renderer generation is failed and already-owned resources are released. Iris-owned render targets, passes, samplers, and pipeline resources are not registered or closed by Photonics.

Tests use backend-interface proxies to verify both resource types are registered and closed, invalid input does not poison the generation, and backend allocation failure tears down earlier allocations.

**Important unresolved capability:** Iris' public backend interface exposes storage-image allocation and compute-pipeline creation, but this adapter does not yet verify per-format atomic storage-image support. The lifecycle's atomic-image capability must remain false until the OpenGL and Vulkan paths are independently probed against the actual integer image format and device limits. The adapter also does not create or dispatch compute pipelines yet.

## Compute pipeline ownership and dispatch

The allocator now creates Iris compute pipelines through
`RenderBackend.createComputePipeline(name, PatchedShader, ProgramSamplers, DrawUniforms)`.
The returned `IrisComputePipelineHandle` is registered with the renderer lifecycle
and is bound to the generation in which it was created.

- Workgroup counts are validated before dispatch.
- Dispatch and pipeline-local-size queries are render-thread guarded.
- Dispatch is rejected until the lifecycle is active and after the owning
  generation has been invalidated.
- A compute dispatch failure marks the generation failed and triggers reverse-
  order cleanup, including closing the compute pipeline and previously allocated
  images/buffers.
- The handle is idempotently closed by lifecycle teardown.

The implementation uses Iris' `ComputePipeline.dispatch(Vector3i, FilledIndirectPointer)`
contract. It does not yet create Photonics compute shader sources or dispatch any
ReSTIR, voxelization, or denoising kernels. Shader binding layouts, sampler
ownership, dispatch dimensions, and barriers still require integration with
actual Photonics shader programs.

## OpenGL/Vulkan capability probe

`IrisBackendCapabilities.probe(lifecycle)` now inspects Iris' initialized
`RenderBackend` on the render thread and distinguishes its concrete
`GlRenderBackend` and `VulkanRenderBackend` implementations.

The minimum Photonics voxel/GI image format is currently probed as 3D
`R32_UINT`:
- **OpenGL:** queries `GL_INTERNALFORMAT_SUPPORTED`,
  `GL_SHADER_IMAGE_STORE`, and `GL_SHADER_IMAGE_ATOMIC` for
  `GL_TEXTURE_3D / GL_R32UI`.
- **Vulkan:** queries optimal-tiling storage-image and storage-image-atomic
  format feature bits, plus `vkGetPhysicalDeviceImageFormatProperties` for
  a 3D image with storage, sampled, and transfer usages.

Both paths report storage buffers, compute dispatch, and synchronization as
available because the corresponding Iris backend implementation exposes those
operations. Unknown or not-yet-initialized backends fail closed. The probe does
not allocate a GPU image and is not a substitute for actual shader compilation
or device runtime testing.

Pure unit tests cover the capability mapping for supported, non-atomic, and
unsupported 3D image cases. The native GL/Vulkan queries still require a
launched game with Iris and have not been exercised in-game.

## Iris pipeline lifecycle hook

A client-only `IrisRenderingPipelineMixin` now calls the Photonics lifecycle
coordinator at:
- `IrisRenderingPipeline.beginLevelRendering()` HEAD — probe the active Iris
  backend once for the current pipeline, start a renderer generation, and arm
  the lifecycle only when the required R32_UINT 3D storage-image and atomic
  capabilities pass.
- `IrisRenderingPipeline.destroy()` HEAD — close the Photonics generation and
  release its resources before Iris tears down its pipeline-owned resources.
- Fabric `CLIENT_STOPPING` — perform the same idempotent cleanup at client exit.

The hook does not replace Iris-owned pipeline objects or render targets. If
capability probing fails, Photonics remains disabled for that pipeline; the
failure is logged once rather than retried every frame. A new pipeline creation
allows a fresh probe.

**Runtime boundary:** the mixin compiles and is registered in the client mixin
configuration, but the injection points and callback thread have not yet been
verified by launching Minecraft 26.3 with Iris 1.12.3. The lifecycle is armed
only as a capability/ownership scaffold. No Photonics render pass, voxel
collection, compute kernel, ReSTIR GI, temporal/spatial reuse, or SVGF dispatch
is registered.

## Current validation boundary

Configuration parsing, registry-backed light catalog expansion, state-aware LightList lookup, and the debug-entry source compile are CI-verified. The debug accessor still needs a launched client. No Photonics renderer lifecycle, GPU resource allocation, Iris/Sodium rendering hook, voxel pass, shader compilation, ReSTIR GI, SVGF denoising, or in-game rendering behavior is currently verified.
