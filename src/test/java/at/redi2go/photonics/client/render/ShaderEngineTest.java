package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class ShaderEngineTest {
    @Test
    void classifiesInstalledEngines() {
        assertEquals(ShaderEngine.NONE, ShaderEngine.of(false, false));
        assertEquals(ShaderEngine.IRIS, ShaderEngine.of(true, false));
        assertEquals(ShaderEngine.VITRAIL, ShaderEngine.of(false, true));
        assertEquals(ShaderEngine.IRIS_AND_VITRAIL, ShaderEngine.of(true, true));
    }

    @Test
    void onlyIrisReportsIris() {
        assertTrue(ShaderEngine.IRIS.hasIris());
        assertTrue(ShaderEngine.IRIS_AND_VITRAIL.hasIris());
        assertFalse(ShaderEngine.VITRAIL.hasIris());
        assertFalse(ShaderEngine.NONE.hasIris());
    }
}
