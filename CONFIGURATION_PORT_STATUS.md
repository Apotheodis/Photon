# Configuration migration — phase 1

**Status:** implemented in the port/configuration-foundation branch; pending CI and review.

## Implemented

- Load config/photonics.json during the common Fabric initializer.
- Create the file on first launch from assets/photonics/default_config.json.
- Keep a last-known-good in-memory configuration when a reload fails.
- Normalize nullable collections and JSON objects after deserialization.
- Save through a sibling temporary file and atomic replace when supported.
- Preserve the original hierarchical defines and lights objects as Gson JsonObject values rather than discarding or prematurely interpreting them.
- Keep the existing snake_case JSON keys explicit through @SerializedName.

## Deliberately not claimed

This phase does not yet migrate the original variable-reference system (*name), typed color/intensity/radius/falloff adapters, block-state/tag/NBT predicates, priority resolution, LightGroup expansion, LightList registration, provider listeners, or config file watcher. The default resource is a safe empty baseline, not the original full light catalog. No dynamic light is registered by this phase.

## Acceptance checks

- Java 25 / Minecraft 26.3 Gradle build passes.
- Built JAR contains PhotonicsConfig.class.
- Built JAR contains valid default JSON with the expected top-level fields and object-shaped light-definition sections.
- Startup config loading is wired to the common entrypoint.

## Next dependency-ordered tasks

1. Port Variable and typed definition adapters.
2. Port LightDefines and color/intensity/radius/falloff value types.
3. Migrate block selector parsing to the 26.3 BlockStateParser API.
4. Port LightGroup, predicate evaluation, and priority behavior.
5. Port LightList, provider registration, observers, and reload lifecycle.
6. Add config file watching on the client executor.
