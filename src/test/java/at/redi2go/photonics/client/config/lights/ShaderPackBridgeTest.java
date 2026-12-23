package at.redi2go.photonics.client.config.lights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import at.redi2go.photonics.client.api.PhotonicsShaderSettings;
import at.redi2go.photonics.client.config.PhotonicsConfig;
import at.redi2go.photonics.client.config.ShaderPackBridge;
import org.junit.jupiter.api.Test;

/**
 * Pure bridge state. Loading a pack installs a provider that rebuilds the light
 * list, which needs a bootstrapped Fabric client; that path is covered in-game
 * by the runtime probe and by ShaderPackLightsPackTest.
 */
final class ShaderPackBridgeTest {
    @Test
    void startsEmptyAndClearIsIdempotent() {
        assertNull(ShaderPackBridge.engine());
        assertNull(PhotonicsConfig.getShaderPackProvider());
        assertEquals(PhotonicsShaderSettings.defaults(), ShaderPackBridge.settings());

        ShaderPackBridge.clear();
        ShaderPackBridge.clear();

        assertNull(ShaderPackBridge.engine());
        assertNull(PhotonicsConfig.getShaderPackProvider());
        assertEquals(PhotonicsShaderSettings.defaults(), ShaderPackBridge.settings());
    }
}
