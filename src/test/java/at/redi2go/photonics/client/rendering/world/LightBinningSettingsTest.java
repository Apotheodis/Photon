package at.redi2go.photonics.client.rendering.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class LightBinningSettingsTest {
    @Test
    void acceptsValidNodeAndWorldDimensions() {
        LightBinningSettings settings = new LightBinningSettings(8, 8, 512);

        assertEquals(8, settings.maxLightsPerNode());
        assertEquals(8, settings.nodeSize());
        assertEquals(512, settings.worldSize());
    }

    @Test
    void rejectsInvalidPerNodeCapacityAndGridDimensions() {
        assertThrows(IllegalArgumentException.class, () -> new LightBinningSettings(0, 8, 512));
        assertThrows(IllegalArgumentException.class, () -> new LightBinningSettings(8, 3, 512));
        assertThrows(IllegalArgumentException.class, () -> new LightBinningSettings(8, 8, 510));
    }
}
