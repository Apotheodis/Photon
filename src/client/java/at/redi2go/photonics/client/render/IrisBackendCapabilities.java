package at.redi2go.photonics.client.render;

import com.mojang.renderpearl.api.GpuFormat;
import java.util.Objects;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.backend.RenderBackend;
import net.irisshaders.iris.opengl.GlRenderBackend;
import net.irisshaders.iris.vulkan.VulkanCommandBridge;
import com.mojang.renderpearl.backend.vulkan.VulkanConst;
import net.irisshaders.iris.vulkan.VulkanRenderBackend;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkImageFormatProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;

/**
 * Probes Iris' active backend for the integer storage-image format used by
 * Photonics voxel/GI data. Must be called after Iris initializes its backend,
 * on the render thread with a current graphics context.
 */
public final class IrisBackendCapabilities {
    private IrisBackendCapabilities() {
    }

    public static long maxStorageBufferSize(RendererLifecycle lifecycle) {
        Objects.requireNonNull(lifecycle, "lifecycle").assertRenderThreadAccess();

        RenderBackend backend = Iris.getRenderBackend();
        if (backend instanceof GlRenderBackend) {
            return GL43C.glGetInteger64(GL43C.GL_MAX_SHADER_STORAGE_BLOCK_SIZE);
        }
        if (backend instanceof VulkanRenderBackend) {
            var device = VulkanCommandBridge.getDevice();
            try (var stack = MemoryStack.stackPush()) {
                var properties = VkPhysicalDeviceProperties.calloc(stack);
                VK10.vkGetPhysicalDeviceProperties(
                    device.vkDevice().getPhysicalDevice(),
                    properties
                );
                return Integer.toUnsignedLong(properties.limits().maxStorageBufferRange());
            }
        }
        return 0L;
    }

    public static RendererLifecycle.Capabilities probe(RendererLifecycle lifecycle) {
        Objects.requireNonNull(lifecycle, "lifecycle").assertRenderThreadAccess();

        final RenderBackend backend;
        try {
            backend = Iris.getRenderBackend();
        } catch (IllegalStateException notInitialized) {
            return unsupported(RendererLifecycle.Backend.UNKNOWN);
        }

        if (backend instanceof GlRenderBackend) {
            return probeOpenGl();
        }
        if (backend instanceof VulkanRenderBackend) {
            return probeVulkan();
        }
        return unsupported(RendererLifecycle.Backend.UNKNOWN);
    }

    static RendererLifecycle.Capabilities fromOpenGlQueries(
        int formatSupported,
        int storageImageSupported,
        int atomicImageSupported
    ) {
        boolean storageImages = formatSupported != GL11C.GL_FALSE
            && storageImageSupported != GL11C.GL_FALSE;
        boolean atomicImages = storageImages && atomicImageSupported != GL11C.GL_FALSE;
        return new RendererLifecycle.Capabilities(
            RendererLifecycle.Backend.OPENGL,
            true,
            storageImages,
            atomicImages,
            true,
            true
        );
    }

    static RendererLifecycle.Capabilities fromVulkanFeatures(
        int optimalTilingFeatures,
        boolean threeDimensionalStorageImageSupported
    ) {
        boolean storageImages = threeDimensionalStorageImageSupported
            && (optimalTilingFeatures & VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) != 0;
        boolean atomicImages = storageImages
            && (optimalTilingFeatures & VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_ATOMIC_BIT) != 0;
        return new RendererLifecycle.Capabilities(
            RendererLifecycle.Backend.VULKAN,
            true,
            storageImages,
            atomicImages,
            true,
            true
        );
    }

    private static RendererLifecycle.Capabilities probeOpenGl() {
        int target = GL12C.GL_TEXTURE_3D;
        int format = GL30C.GL_R32UI;
        return fromOpenGlQueries(
            GL43C.glGetInternalformati(target, format, GL43C.GL_INTERNALFORMAT_SUPPORTED),
            GL43C.glGetInternalformati(target, format, GL43C.GL_SHADER_IMAGE_STORE),
            GL43C.glGetInternalformati(target, format, GL43C.GL_SHADER_IMAGE_ATOMIC)
        );
    }

    private static RendererLifecycle.Capabilities probeVulkan() {
        var device = VulkanCommandBridge.getDevice();
        try (var stack = MemoryStack.stackPush()) {
            var formatProperties = VkFormatProperties.calloc(stack);
            VK10.vkGetPhysicalDeviceFormatProperties(
                device.vkDevice().getPhysicalDevice(),
                VulkanConst.toVk(GpuFormat.R32_UINT),
                formatProperties
            );

            int usage = VK10.VK_IMAGE_USAGE_STORAGE_BIT
                | VK10.VK_IMAGE_USAGE_SAMPLED_BIT
                | VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT
                | VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT;
            var imageProperties = VkImageFormatProperties.calloc(stack);
            int result = VK10.vkGetPhysicalDeviceImageFormatProperties(
                device.vkDevice().getPhysicalDevice(),
                VulkanConst.toVk(GpuFormat.R32_UINT),
                VK10.VK_IMAGE_TYPE_3D,
                VK10.VK_IMAGE_TILING_OPTIMAL,
                usage,
                0,
                imageProperties
            );
            boolean imageSupported = result == VK10.VK_SUCCESS
                && imageProperties.maxExtent().width() >= 1
                && imageProperties.maxExtent().height() >= 1
                && imageProperties.maxExtent().depth() >= 1;

            return fromVulkanFeatures(
                formatProperties.optimalTilingFeatures(),
                imageSupported
            );
        }
    }

    private static RendererLifecycle.Capabilities unsupported(RendererLifecycle.Backend backend) {
        return new RendererLifecycle.Capabilities(backend, false, false, false, false, false);
    }
}
