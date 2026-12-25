# Minecraft 26.3 client runtime test

`.github/workflows/minecraft-runtime-test.yml` launches the real Fabric client
with [mc-runtime-test](https://github.com/headlesshq/mc-runtime-test) on a
GitHub-hosted Ubuntu runner: Xorg dummy display and Mesa lavapipe (software
Vulkan). The OpenGL context is rejected there (`Couldn't find matching GLX
visual`), so the client runs on its Vulkan backend.

## Legs

| Leg | Shader engine | Shader pack |
| --- | --- | --- |
| `vanilla-vulkan` | none | none |
| `iris-nopack-vulkan` | Iris 1.12.3+26.3, Sodium 0.9.4 | none |
| `iris-vulkan` | Iris 1.12.3+26.3, Sodium 0.9.4 | `ci/shaderpacks/photonics-test` |
| `vitrail-vulkan` | Vitrail 0.13.0-beta, Sodium 0.9.2 | `ci/shaderpacks/photonics-test` |

All legs use Fabric API 0.170.0+26.3 and the freshly built Photonics JAR.

## Verdict

The probe (`-Dphotonics.runtimeTest=true`) logs one line,
`Photonics probe result: PASS|FAIL - ...`, and a leg passes only on `PASS` for
its expected engine. That requires:

1. A diamond block placed on the integrated server reaches the client, and
   `LevelChunkBlockUpdateMixin` records it.
2. The renderer reaches `ACTIVE` with its allocator and registries.
3. The Vulkan voxel self-test matches the CPU result.
4. With a pack: the expected engine loaded it, `maxLights` is 1234 (conditional
   resolved), `block.properties` makes diamond a traced light, and the placed
   block is collected.

## Easy ways to break it

- mc-runtime-test quits at player tick 100. `McRuntimeTestMixin` holds it through
  `McRuntimeTest.tickHook()` until there is a verdict (limit: tick 1200). Keep
  `mc-runtime-test-version` pinned.
- Copying a pack does not enable it: Iris needs `config/iris.properties`, Vitrail
  needs `vitrail/pack.txt`.

## Not covered

No lighting pass is ported yet, so nothing visual is checked. Only software
Vulkan is used: real GPU drivers and performance are untested. Switching shader
packs while in a world is not tested.
