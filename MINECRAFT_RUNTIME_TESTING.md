# Minecraft 26.3 client runtime test

The `Minecraft 26.3 client runtime test` workflow uses
[headlesshq/mc-runtime-test](https://github.com/marketplace/actions/mc-runtime-test)
to launch the actual Minecraft 26.3 Fabric client in a GitHub-hosted runner
with Xvfb and Mesa's llvmpipe software OpenGL renderer.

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
5. Logs an explicit pass marker and exits the client.

The workflow requires that pass marker in `run/logs/latest.log`; a client
launch that merely reaches the title screen or world without completing the
probe does not pass. Logs and crash reports are uploaded as an artifact.

## Coverage and limits

This exercises the real Minecraft/Fabric/Iris/Sodium/Photonics loader stack,
singleplayer world creation, chunk delivery, server-to-client block updates,
and the LevelChunk Mixin. The workflow installs Mesa llvmpipe and verifies that Xvfb's GLX stack responds.
However, the Minecraft/LWJGL client currently still reports `Couldn't find
matching GLX visual` when creating its own OpenGL context. The runtime probe
therefore validates world and block-update logic but does not yet validate
Photonics' GPU-backed Iris lifecycle or rendered pixels. This is not hardware
OpenGL and does not prove Vulkan compatibility or performance.

No shaderpack is loaded yet. Photonics still has no active voxel/GI render
pass, so ReSTIR GI, temporal/spatial reservoir reuse, and SVGF cannot yet be
visually validated. The test does not replace an in-game test on real hardware.

Browser-native ports are experimental alternate runtimes and are not
authoritative for native LWJGL/Iris behavior. The cloud-hosted official client
runtime is the primary automated integration gate.
