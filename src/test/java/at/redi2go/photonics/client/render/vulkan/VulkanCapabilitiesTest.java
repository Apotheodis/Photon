package at.redi2go.photonics.client.render.vulkan;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.lwjgl.vulkan.VK10;

final class VulkanCapabilitiesTest {
    @Test
    void vulkanProbeRequiresThreeDimensionalStorageAndAtomicFormatFeatures() {
        int features = VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT
            | VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_ATOMIC_BIT;
        var supported = VulkanCapabilities.fromFeatures(features, true);
        assertTrue(supported.supportsPhotonicsRenderer());

        var noAtomicFeature = VulkanCapabilities.fromFeatures(
            VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT, true
        );
        assertTrue(noAtomicFeature.storageImages());
        assertFalse(noAtomicFeature.atomicStorageImages());

        var no3dImage = VulkanCapabilities.fromFeatures(features, false);
        assertFalse(no3dImage.storageImages());
        assertFalse(no3dImage.atomicStorageImages());
    }
}
