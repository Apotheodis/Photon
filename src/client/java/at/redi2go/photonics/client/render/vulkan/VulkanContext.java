package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.mixin.FrontendGpuDeviceAccessor;
import at.redi2go.photonics.client.mixin.VulkanCommandEncoderInvoker;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * Access to the Vulkan device Minecraft itself runs on. Iris and Vitrail both
 * record into this same device, so work recorded here is ordered with theirs.
 */
public final class VulkanContext {
    private VulkanContext() {
    }

    /** The game's Vulkan device, or null when the game runs on another backend. */
    public static VulkanDevice deviceOrNull() {
        return RenderSystem.tryGetDevice() instanceof FrontendGpuDeviceAccessor device
            && device.photonics$backend() instanceof VulkanDevice vulkan ? vulkan : null;
    }

    public static VulkanDevice device() {
        VulkanDevice device = deviceOrNull();
        if (device == null) throw new IllegalStateException("Minecraft is not running on Vulkan");
        return device;
    }

    /** The command buffer being recorded. Compute and transfers are illegal inside a render pass. */
    public static VkCommandBuffer commandBuffer() {
        if (isInRenderPass()) {
            throw new IllegalStateException("Photonics cannot record compute work inside a render pass");
        }
        return ((VulkanCommandEncoderInvoker) device().createCommandEncoder()).photonics$commandBuffer();
    }

    public static boolean isInRenderPass() {
        return RenderSystem.getDevice().createCommandEncoder() instanceof FrontendCommandEncoder encoder
            && encoder.isInRenderPass();
    }

    /** Runs after every submission that may still reference the resource has completed. */
    public static void destroyLater(Runnable destructor) {
        device().createCommandEncoder().queueForDestroy(destructor::run);
    }
}
