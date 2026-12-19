package at.redi2go.photonics.client.rendering.world;

/** Immutable dimensions for the optional spatial light-bin registry. */
public record LightBinningSettings(int maxLightsPerNode, int nodeSize, int worldSize) {
    public LightBinningSettings {
        if (maxLightsPerNode < 1 || maxLightsPerNode > Short.MAX_VALUE) {
            throw new IllegalArgumentException("maxLightsPerNode must be in [1, 32767]");
        }
        if (nodeSize < 1 || 16 % nodeSize != 0 || worldSize < nodeSize || worldSize % nodeSize != 0) {
            throw new IllegalArgumentException("nodeSize must divide 16 and worldSize must be a multiple of nodeSize");
        }
    }
}
