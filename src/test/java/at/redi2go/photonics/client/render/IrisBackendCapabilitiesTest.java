package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;

final class IrisBackendCapabilitiesTest {
    @Test
    void openGlProbeRequiresFormatStorageAndAtomicSupport() {
        var supported = IrisBackendCapabilities.fromOpenGlQueries(
            GL11C.GL_TRUE, GL11C.GL_TRUE, GL11C.GL_TRUE
        );
        assertTrue(supported.supportsPhotonicsRenderer());

        var noAtomics = IrisBackendCapabilities.fromOpenGlQueries(
            GL11C.GL_TRUE, GL11C.GL_TRUE, GL11C.GL_FALSE
        );
        assertFalse(noAtomics.supportsPhotonicsRenderer());
        assertTrue(noAtomics.missingRequirements().contains("atomic storage-image operations"));

        var unsupportedFormat = IrisBackendCapabilities.fromOpenGlQueries(
            GL11C.GL_FALSE, GL11C.GL_TRUE, GL11C.GL_TRUE
        );
        assertFalse(unsupportedFormat.storageImages());
        assertFalse(unsupportedFormat.atomicStorageImages());
    }
}
