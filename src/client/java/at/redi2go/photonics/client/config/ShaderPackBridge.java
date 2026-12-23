package at.redi2go.photonics.client.config;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.api.PhotonicsShaderSettings;

/** Where Iris and Vitrail hand over the Photonics part of the pack they just loaded. */
public final class ShaderPackBridge {
    private static volatile PhotonicsShaderSettings settings = PhotonicsShaderSettings.defaults();
    private static volatile String engine;

    private ShaderPackBridge() {
    }

    /** @param source raw shaders.properties, whose tail may carry the Photonics JSON */
    public static void load(String fromEngine, String source, PhotonicsShaderSettings parsed, PackBlockIds ids) {
        settings = parsed;
        engine = fromEngine;
        try {
            PhotonicsConfig.setShaderPackProvider(ShaderPackLights.parse(source, ids));
            Photonics.info("Loaded Photonics light definitions from the active {} shader pack.", fromEngine);
        } catch (RuntimeException exception) {
            PhotonicsConfig.setShaderPackProvider(null);
            Photonics.error("Could not load Photonics light definitions from shaders.properties.", exception);
        }
    }

    public static void clear() {
        settings = PhotonicsShaderSettings.defaults();
        engine = null;
        PhotonicsConfig.setShaderPackProvider(null);
    }

    /** Settings of the active pack, or the defaults when none is loaded. */
    public static PhotonicsShaderSettings settings() {
        return settings;
    }

    /** The engine that loaded the active pack, or null. */
    public static String engine() {
        return engine;
    }
}
