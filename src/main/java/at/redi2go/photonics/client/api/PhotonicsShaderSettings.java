package at.redi2go.photonics.client.api;

import java.io.IOException;
import java.io.StringReader;
import java.util.Properties;
import java.util.function.Consumer;

/** Immutable, independently testable parser for Photonics keys in shaders.properties. */
public record PhotonicsShaderSettings(
    Boolean photonicsEnabled,
    float renderScale,
    int maxLights,
    AlphaMode alphaMode,
    float enchantmentGlintStrength,
    Boolean separateHandheldRays,
    Boolean giEnabled,
    Boolean blockLightEnabled,
    Boolean handheldLightEnabled,
    Boolean lightBinningEnabled,
    Boolean voxelizeLava,
    LightingMode lightingMode,
    int restirInitialSamples,
    int restirSpatialReuseSamples,
    float restirSpatialReuseRadius,
    int restirAccumulationFrames,
    Boolean restirSoftShadows,
    Boolean restirCombinedGi,
    int restirDenoiserPasses,
    int maxSamples
) {
    public static PhotonicsShaderSettings defaults() {
        return new PhotonicsShaderSettings(
            null,
            PhotonicsProperties.DEFAULT_RENDER_SCALE,
            PhotonicsProperties.DEFAULT_MAX_LIGHTS,
            PhotonicsProperties.DEFAULT_ALPHA_MODE,
            PhotonicsProperties.DEFAULT_ENCHANTMENT_GLINT_STRENGTH,
            null, null, null, null, null, null,
            PhotonicsProperties.DEFAULT_LIGHTING_MODE,
            PhotonicsProperties.DEFAULT_RESTIR_INITIAL_SAMPLES,
            PhotonicsProperties.DEFAULT_RESTIR_SPATIAL_REUSE_SAMPLES,
            PhotonicsProperties.DEFAULT_RESTIR_SPATIAL_REUSE_RADIUS,
            PhotonicsProperties.DEFAULT_RESTIR_ACCUMULATION_FRAMES,
            null, null,
            PhotonicsProperties.DEFAULT_RESTIR_DENOISER_PASSES,
            PhotonicsProperties.DEFAULT_MAX_SAMPLES
        );
    }

    public static PhotonicsShaderSettings parse(String source, Consumer<String> warning) {
        Properties properties = new Properties();
        try {
            properties.load(new StringReader(source));
        } catch (IOException exception) {
            warning.accept("Could not parse shaders.properties: " + exception.getMessage());
            return defaults();
        }

        PhotonicsShaderSettings defaults = defaults();
        return new PhotonicsShaderSettings(
            bool(properties, "photonics.enabled", defaults.photonicsEnabled, warning),
            decimal(properties, "photonics.renderScale", defaults.renderScale, true, warning),
            positiveInt(properties, "photonics.maxLights", defaults.maxLights, warning),
            enumValue(properties, "photonics.alphaMode", AlphaMode.class, defaults.alphaMode, warning),
            decimal(properties, "photonics.enchantmentGlintStrength", defaults.enchantmentGlintStrength, false, warning),
            bool(properties, "photonics.useSeparateHandheldRays", defaults.separateHandheldRays, warning),
            bool(properties, "photonics.enableGi", defaults.giEnabled, warning),
            bool(properties, "photonics.enableBlockLight", defaults.blockLightEnabled, warning),
            bool(properties, "photonics.enableHandheldLight", defaults.handheldLightEnabled, warning),
            bool(properties, "photonics.enableLightBinning", defaults.lightBinningEnabled, warning),
            bool(properties, "photonics.voxelizeLava", defaults.voxelizeLava, warning),
            enumValue(properties, "photonics.lightingMode", LightingMode.class, defaults.lightingMode, warning),
            positiveInt(properties, "photonics.restirInitialSamples", defaults.restirInitialSamples, warning),
            positiveInt(properties, "photonics.restirSpatialReuseSamples", defaults.restirSpatialReuseSamples, warning),
            decimal(properties, "photonics.restirSpatialReuseRadius", defaults.restirSpatialReuseRadius, false, warning),
            positiveInt(properties, "photonics.restirAccumulationFrames", defaults.restirAccumulationFrames, warning),
            bool(properties, "photonics.restirSoftShadows", defaults.restirSoftShadows, warning),
            bool(properties, "photonics.restirCombinedGi", defaults.restirCombinedGi, warning),
            nonNegativeInt(properties, "photonics.restirDenoiserPasses", defaults.restirDenoiserPasses, warning),
            positiveInt(properties, "photonics.maxSamples", defaults.maxSamples, warning)
        );
    }

    private static Boolean bool(Properties properties, String key, Boolean fallback, Consumer<String> warning) {
        String value = properties.getProperty(key);
        if (value == null) return fallback;
        if ("true".equalsIgnoreCase(value.trim())) return true;
        if ("false".equalsIgnoreCase(value.trim())) return false;
        warning.accept("Invalid boolean for " + key + ": " + value);
        return fallback;
    }

    private static int positiveInt(Properties properties, String key, int fallback, Consumer<String> warning) {
        return integer(properties, key, fallback, 1, warning);
    }

    private static int nonNegativeInt(Properties properties, String key, int fallback, Consumer<String> warning) {
        return integer(properties, key, fallback, 0, warning);
    }

    private static int integer(Properties properties, String key, int fallback, int minimum, Consumer<String> warning) {
        String value = properties.getProperty(key);
        if (value == null) return fallback;
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed < minimum) throw new NumberFormatException("below minimum " + minimum);
            return parsed;
        } catch (NumberFormatException exception) {
            warning.accept("Invalid integer for " + key + ": " + value);
            return fallback;
        }
    }

    private static float decimal(
        Properties properties, String key, float fallback, boolean strictlyPositive, Consumer<String> warning
    ) {
        String value = properties.getProperty(key);
        if (value == null) return fallback;
        try {
            float parsed = Float.parseFloat(value.trim());
            if (!Float.isFinite(parsed) || (strictlyPositive ? parsed <= 0.0F : parsed < 0.0F)) {
                throw new NumberFormatException("out of range");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            warning.accept("Invalid float for " + key + ": " + value);
            return fallback;
        }
    }

    private static <E extends Enum<E>> E enumValue(
        Properties properties, String key, Class<E> type, E fallback, Consumer<String> warning
    ) {
        String value = properties.getProperty(key);
        if (value == null) return fallback;
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            warning.accept("Invalid value for " + key + ": " + value);
            return fallback;
        }
    }
}
