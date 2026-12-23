package at.redi2go.photonics.client.render;

import net.fabricmc.loader.api.FabricLoader;

/** Which shader mods share this game instance with Photonics. */
public enum ShaderEngine {
    NONE,
    IRIS,
    VITRAIL,
    /** Both installed. Iris 1.12+ and Vitrail each draw on Vulkan, so only one should be. */
    IRIS_AND_VITRAIL;

    private static final ShaderEngine INSTALLED = of(isLoaded("iris"), isLoaded("vitrail"));

    static ShaderEngine of(boolean iris, boolean vitrail) {
        if (iris && vitrail) return IRIS_AND_VITRAIL;
        if (iris) return IRIS;
        return vitrail ? VITRAIL : NONE;
    }

    private static boolean isLoaded(String mod) {
        return FabricLoader.getInstance().isModLoaded(mod);
    }

    public static ShaderEngine installed() {
        return INSTALLED;
    }

    public boolean hasIris() {
        return this == IRIS || this == IRIS_AND_VITRAIL;
    }
}
