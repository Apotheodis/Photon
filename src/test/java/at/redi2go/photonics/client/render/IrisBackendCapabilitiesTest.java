package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.vulkan.VK10;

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

    @Test
    void vulkanProbeRequiresThreeDimensionalStorageAndAtomicFormatFeatures() {
        int features = VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT
            | VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_ATOMIC_BIT;
        var supported = IrisBackendCapabilities.fromVulkanFeatures(features, true);
        assertTrue(supported.supportsPhotonicsRenderer());

        var noAtomicFeature = IrisBackendCapabilities.fromVulkanFeatures(
            VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT, true
        );
        assertTrue(noAtomicFeature.storageImages());
        assertFalse(noAtomicFeature.atomicStorageImages());

        var no3dImage = IrisBackendCapabilities.fromVulkanFeatures(features, false);
        assertFalse(no3dImage.storageImages());
        assertFalse(no3dImage.atomicStorageImages());
    }
}
