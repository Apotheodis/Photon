package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.render.RendererLifecycle;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkImageFormatProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;

/** Queries the running Vulkan device for what the voxel/GI renderer needs. */
public final class VulkanCapabilities {
    private VulkanCapabilities() {
    }

    public static long maxStorageBufferSize() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var properties = VkPhysicalDeviceProperties.calloc(stack);
            VK10.vkGetPhysicalDeviceProperties(
                VulkanContext.device().vkDevice().getPhysicalDevice(), properties
            );
            return Integer.toUnsignedLong(properties.limits().maxStorageBufferRange());
        }
    }

    public static RendererLifecycle.Capabilities probe() {
        var physicalDevice = VulkanContext.device().vkDevice().getPhysicalDevice();
        int format = VulkanConst.toVk(GpuFormat.R32_UINT);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var formatProperties = VkFormatProperties.calloc(stack);
            VK10.vkGetPhysicalDeviceFormatProperties(physicalDevice, format, formatProperties);

            var imageProperties = VkImageFormatProperties.calloc(stack);
            int result = VK10.vkGetPhysicalDeviceImageFormatProperties(
                physicalDevice,
                format,
                VK10.VK_IMAGE_TYPE_3D,
                VK10.VK_IMAGE_TILING_OPTIMAL,
                VK10.VK_IMAGE_USAGE_STORAGE_BIT
                    | VK10.VK_IMAGE_USAGE_SAMPLED_BIT
                    | VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT
                    | VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT,
                0,
                imageProperties
            );
            return fromFeatures(formatProperties.optimalTilingFeatures(), result == VK10.VK_SUCCESS);
        }
    }

    static RendererLifecycle.Capabilities fromFeatures(int optimalTilingFeatures, boolean image3dSupported) {
        boolean storageImages = image3dSupported
            && (optimalTilingFeatures & VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) != 0;
        boolean atomicImages = storageImages
            && (optimalTilingFeatures & VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_ATOMIC_BIT) != 0;
        return new RendererLifecycle.Capabilities(
            RendererLifecycle.Backend.VULKAN, true, storageImages, atomicImages, true, true
        );
    }
}
