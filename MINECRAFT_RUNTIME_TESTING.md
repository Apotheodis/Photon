# Minecraft 26.3 client runtime test

The `Minecraft 26.3 client runtime test` workflow uses
[headlesshq/mc-runtime-test](https://github.com/marketplace/actions/mc-runtime-test)
to launch the actual Minecraft 26.3 Fabric client in a GitHub-hosted runner
with an Xorg dummy display and Mesa's llvmpipe software OpenGL renderer.

## Runtime profile

- Minecraft 26.3
- Fabric Loader 0.20.1
- Fabric API 0.170.0+26.3
- Iris 1.12.3+26.3
- Sodium 0.9.4+26.3
- The freshly built Photonics JAR

## Photonics runtime probe

When launched with `-Dphotonics.runtimeTest=true`, Photonics waits until the
runtime helper has entered a single-player world. It then:

1. Finds an air block above the local player in a loaded chunk.
2. Schedules a diamond-block placement on the integrated server thread.
3. Waits for the client to receive the block update.
4. Verifies the client block state and that
   `LevelChunkBlockUpdateMixin` recorded the update.
5. Allows additional render ticks for Iris to begin its world pipeline.
6. Requires `PhotonicsRenderer` to reach `ACTIVE` with its GPU allocator and
   block/light/world registries initialized before logging a pass marker.

The workflow requires that pass marker in `run/logs/latest.log`; a client
launch that merely reaches the title screen or world without completing the
probe does not pass. Logs and crash reports are uploaded as an artifact.

## Coverage and limits

This exercises the real Minecraft/Fabric/Iris/Sodium/Photonics loader stack,
singleplayer world creation, chunk delivery, server-to-client block updates,
and the LevelChunk Mixin. The workflow now starts an Xorg dummy display rather than Xvfb, installs Mesa
llvmpipe, and verifies that the server exposes GLX visuals before launching
Minecraft. The Xorg dummy driver is intended to provide a fuller GLX visual
configuration than Xvfb. The MC-Runtime-Test action normally uses HeadlessMC's LWJGL patch when it runs
without Xvfb. The workflow therefore keeps the action's Xvfb mode enabled but
replaces its `xvfb-run` wrapper with a small shim that routes the game to the
already-running Xorg dummy display. This avoids HeadlessMC's patched LWJGL
memory functions while retaining the real Xorg GLX context. The earlier
HeadlessMC path caused Sodium's version detector to report an empty LWJGL
version and then crashed in `Unsafe_PutFloat`; neither Sodium's version-check
bypass nor the Java compact-header workaround is used in the native-LWJGL run.
Minecraft still rejects the OpenGL context with `Couldn't find matching GLX
visual`, but Iris successfully falls back to Vulkan 1.4.318 on Mesa llvmpipe.
The block-update probe passed with that Vulkan software backend. The next
runtime-test revision additionally requires the Iris pipeline hook to activate
Photonics' renderer lifecycle and allocate its registries before the test can
pass. This is still software rendering, not a physical GPU; hardware OpenGL,
physical Vulkan, and performance remain separate release gates.

No shaderpack is loaded yet. Photonics still has no active voxel/GI render
pass, so ReSTIR GI, temporal/spatial reservoir reuse, and SVGF cannot yet be
visually validated. The test does not replace an in-game test on real hardware.

Browser-native ports are experimental alternate runtimes and are not
authoritative for native LWJGL/Iris behavior. The cloud-hosted official client
runtime is the primary automated integration gate.
