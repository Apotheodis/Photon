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
5. Logs an explicit pass marker and exits the client.

The workflow requires that pass marker in `run/logs/latest.log`; a client
launch that merely reaches the title screen or world without completing the
probe does not pass. Logs and crash reports are uploaded as an artifact.

## Coverage and limits

This exercises the real Minecraft/Fabric/Iris/Sodium/Photonics loader stack,
singleplayer world creation, chunk delivery, server-to-client block updates,
and the LevelChunk Mixin. The workflow now starts an Xorg dummy display rather than Xvfb, installs Mesa
llvmpipe, and verifies that the server exposes GLX visuals before launching
Minecraft. The Xorg dummy driver is intended to provide a fuller GLX visual
configuration than Xvfb. HeadlessMC's LWJGL instrumentation makes Sodium's
version detector report an empty installed version even though the loaded
library path is LWJGL 3.4.3, the exact required version. The CI-only
`-Dsodium.checks.issue2561=false` flag bypasses that false positive; it must
not be copied into normal user launch arguments. The next attempt also disables
Java 25 compact object headers because the first run progressed past Sodium's
check but crashed in `Unsafe_PutFloat` during Sodium's memory intrinsics. That
JVM workaround is experimental until the next client run confirms it. This is
still software rendering, not a physical GPU; Vulkan compatibility and
performance remain separate release gates.

No shaderpack is loaded yet. Photonics still has no active voxel/GI render
pass, so ReSTIR GI, temporal/spatial reservoir reuse, and SVGF cannot yet be
visually validated. The test does not replace an in-game test on real hardware.

Browser-native ports are experimental alternate runtimes and are not
authoritative for native LWJGL/Iris behavior. The cloud-hosted official client
runtime is the primary automated integration gate.
