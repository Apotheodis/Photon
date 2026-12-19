# Iris ShaderPack light provider — phase 2

**Status:** implementation added on branch build/iris-shaderpack-light-provider-clean; pending CI.

## Implemented

- Read the active Iris ShaderPack's shaders.properties after Iris has built its IdMap.
- Extract the trailing Photonics JSON payload, including the legacy backtick-quoted JSON form.
- Deserialize shader-pack light definitions using PhotonicsConfig's registered adapters.
- Implement a LightsProvider backed by Iris 1.12.3 IdMap block and tag entries.
- Resolve Iris block IDs and tag IDs to Minecraft 26.3 registries.
- Apply partial block-state property predicates and avoid duplicating blocks already represented by explicit block ID entries.
- Resolve shader-pack light-block references through Variable.Owner and feed resulting groups into PhotonicsConfig's provider registry.
- Add unit tests for JSON payload extraction and CI checks for the ShaderPack mixin/provider classes.

## Iris 26.3 API compatibility

This port uses IdMap.getBlockProperties(), IdMap.getTagEntries(), BlockEntry.id()/propertyPredicates(), TagEntry.id()/propertyPredicates(), and ShaderPack.getIdMap(). It does not rely on the older intermediary Minecraft registry names.

## Remaining

- Remove the provider when Iris unloads or disables a shader pack.
- Inject Photonics shader defines into Iris's program environment.
- Port shader patching and uniform registration.
- Test mixin application and shader-pack loading in an actual 26.3 client.
- Renderer implementation and Sodium integration remain outstanding.
