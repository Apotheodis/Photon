# Iris shader-pack properties — phase 1

**Status:** implementation and unit tests added in the build/iris-shader-properties branch; pending CI and review.

## Implemented

- Port the PhotonicsProperties API interface and alpha/lighting mode enums.
- Parse Photonics directives from the Iris-preprocessed shaders.properties contents.
- Inject the parsed settings into Iris 1.12.3's ShaderProperties constructor.
- Keep defaults for absent directives and reject malformed/non-finite values safely.
- Expose render scale, light limits, alpha mode, GI/block/handheld toggles, voxelization, ReSTIR sample counts, spatial reuse radius, accumulation frames, denoiser passes, and max samples.
- Add unit tests for defaults, complete directive parsing, and invalid-value fallback.
- Verify that the mixin class and metadata are packaged in the built JAR.

## Verified Iris 26.3 API facts

The Iris 26.3 branch exposes the ShaderProperties(String, ShaderPackOptions, Iterable<StringPair>) constructor and the PropertiesPreprocessor.preprocessSource(String, ShaderPackOptions, Iterable<StringPair>) entry point. The mixin targets that constructor directly and avoids the older lambda$new$54 local-capture hook.

## Remaining

- Inject Photonics compile-time defines into Iris shader preprocessing.
- Port ShaderPackLights against the 26.3 IdMap/BlockEntry/TagEntry APIs.
- Port ShaderPack patch loading and uniform insertion.
- Validate mixin application in a real client launch with Iris 1.12.3.
- Renderer lifecycle, Vulkan/OpenGL backend handling, and Sodium hooks remain separate phases.
