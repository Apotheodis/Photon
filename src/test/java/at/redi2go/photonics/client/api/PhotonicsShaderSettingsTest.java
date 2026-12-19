package at.redi2go.photonics.client.api;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PhotonicsShaderSettingsTest {
    @Test
    void preservesDefaultsWhenDirectivesAreAbsent() {
        PhotonicsShaderSettings settings = PhotonicsShaderSettings.parse("", ignored -> fail(ignored));
        assertNull(settings.photonicsEnabled());
        assertEquals(1.0F, settings.renderScale());
        assertEquals(1000, settings.maxLights());
        assertEquals(AlphaMode.NONE, settings.alphaMode());
        assertEquals(LightingMode.BASIC, settings.lightingMode());
        assertEquals(32, settings.restirInitialSamples());
        assertEquals(20, settings.maxSamples());
    }

    @Test
    void parsesShaderPackDirectives() {
        String properties = """
            photonics.enabled = true
            photonics.renderScale = 0.75
            photonics.maxLights = 2048
            photonics.alphaMode = voxel
            photonics.enchantmentGlintStrength = 0.35
            photonics.useSeparateHandheldRays = false
            photonics.enableGi = true
            photonics.enableBlockLight = false
            photonics.enableHandheldLight = true
            photonics.enableLightBinning = false
            photonics.voxelizeLava = true
            photonics.lightingMode = restir
            photonics.restirInitialSamples = 64
            photonics.restirSpatialReuseSamples = 8
            photonics.restirSpatialReuseRadius = 12.5
            photonics.restirAccumulationFrames = 48
            photonics.restirSoftShadows = true
            photonics.restirCombinedGi = false
            photonics.restirDenoiserPasses = 0
            photonics.maxSamples = 40
            """;
        PhotonicsShaderSettings settings = PhotonicsShaderSettings.parse(properties, ignored -> fail(ignored));
        assertTrue(settings.photonicsEnabled());
        assertEquals(0.75F, settings.renderScale());
        assertEquals(2048, settings.maxLights());
        assertEquals(AlphaMode.VOXEL, settings.alphaMode());
        assertEquals(0.35F, settings.enchantmentGlintStrength());
        assertFalse(settings.separateHandheldRays());
        assertTrue(settings.giEnabled());
        assertFalse(settings.blockLightEnabled());
        assertTrue(settings.handheldLightEnabled());
        assertFalse(settings.lightBinningEnabled());
        assertTrue(settings.voxelizeLava());
        assertEquals(LightingMode.RESTIR, settings.lightingMode());
        assertEquals(64, settings.restirInitialSamples());
        assertEquals(8, settings.restirSpatialReuseSamples());
        assertEquals(12.5F, settings.restirSpatialReuseRadius());
        assertEquals(48, settings.restirAccumulationFrames());
        assertTrue(settings.restirSoftShadows());
        assertFalse(settings.restirCombinedGi());
        assertEquals(0, settings.restirDenoiserPasses());
        assertEquals(40, settings.maxSamples());
    }

    @Test
    void invalidDirectivesWarnAndFallBackSafely() {
        ArrayList<String> warnings = new ArrayList<>();
        PhotonicsShaderSettings settings = PhotonicsShaderSettings.parse("""
            photonics.enabled = maybe
            photonics.renderScale = NaN
            photonics.maxLights = 0
            photonics.alphaMode = invalid
            photonics.lightingMode = invalid
            photonics.restirDenoiserPasses = -1
            photonics.maxSamples = 0
            """, warnings::add);
        assertNull(settings.photonicsEnabled());
        assertEquals(1.0F, settings.renderScale());
        assertEquals(1000, settings.maxLights());
        assertEquals(AlphaMode.NONE, settings.alphaMode());
        assertEquals(LightingMode.BASIC, settings.lightingMode());
        assertEquals(5, settings.restirDenoiserPasses());
        assertEquals(20, settings.maxSamples());
        assertEquals(7, warnings.size());
    }
}
