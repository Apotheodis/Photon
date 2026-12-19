# Default light catalog migration

The default configuration is restored from the recovered Photonics 0.3.4 JAR, whose embedded metadata targets Minecraft 1.21.11. The 26.3 default schema's `enable_voxelized_blocks` toggle is retained as `true` because the original 1.21.11 resource predates that field. It is a porting baseline, not an assertion that the old resource was already compatible with Minecraft 26.3.

- Original source resource: `src/main/resources/assets/photonics/default_config.json` in the recovered JAR.
- Original resource SHA-256: `ba1d3a7dcf5af2c33d70ec4e0c8cde2527885a09e1af11ec47cd0078ab30b5ee`.
- Ported resource SHA-256: `b52c4e7d8475c12849c31e06c16efed2a167cf765014811257a77622edd4f4df`.
- Catalog inventory: 63 groups, 137 block selectors, 108 unique block identifiers, and 19 voxelized-block entries.
- All 27 color definitions and numeric named references are preserved.

A duplicate selector in the original `oxidized_bulb` group named `minecraft:waxed_weathered_copper_bulb[lit=true]` was corrected to `minecraft:waxed_oxidized_copper_bulb[lit=true]`. The recovered source archive is not modified.

`DefaultLightCatalogTest` initializes the Minecraft 26.3 built-in registries, parses the resource using the port's Gson adapters, resolves named definitions, expands all groups, and checks the generated `LightList`. CI must pass this test before the catalog change is merged. This is registry/configuration validation only; client runtime and renderer behavior remain unverified.

Preserve Redi2Go attribution and the non-commercial and other authorization terms in `Port_Authorization.txt`.
