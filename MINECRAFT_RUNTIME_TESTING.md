# Minecraft 26.3 client runtime test

The `Minecraft 26.3 client runtime test` workflow uses
[headlesshq/mc-runtime-test](https://github.com/marketplace/actions/mc-runtime-test)
to launch the actual Minecraft 26.3 Fabric client in a GitHub-hosted runner
with a virtual display (Xvfb).

## What this test covers

- Resolves and launches the official Minecraft 26.3 client through HeadlessMC.
- Installs Fabric Loader 0.20.1, Fabric API 0.170.0+26.3, Iris 1.12.3+26.3, and Sodium 0.9.4+26.3.
- Places the freshly built Photonics JAR in the client mods directory.
- Runs the runtime-test helper, which enters a single-player world, waits for
  chunks, and exits. This catches launcher, entrypoint, Mixin, dependency, and
  basic world-boot failures that a Gradle compilation alone cannot detect.

The workflow runs for pull requests touching source/build files and can also
be started manually with `workflow_dispatch`.

## Test limits

This is a headless client smoke test, not an interactive browser-play session
or a rendering benchmark. It does not yet install Iris or Sodium, load a
shaderpack, inspect pixels, or prove OpenGL/Vulkan shader correctness. The
Photonics port currently has no active voxel/GI render pass, so ReSTIR GI and
SVGF cannot yet be visually validated. The workflow also does not replace a
manual in-game test on a real GPU.

The separate browser-port projects are experimental alternate runtimes; they
must not be treated as authoritative for Minecraft's native LWJGL/Iris
rendering behavior. Use the official client runtime smoke test as the first
gate, then add Iris/Sodium and shaderpack-specific tests as those integrations
become runnable.
