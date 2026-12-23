package at.redi2go.photonics.client.render.vulkan;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.VK12;
import org.lwjgl.vulkan.VkBufferCreateInfo;

/**
 * A device-local storage buffer. Minecraft's own buffer API has no storage
 * usage flag, so the buffer is allocated through the game's VMA allocator. It
 * is still a regular GpuBuffer for the game's upload and copy commands.
 */
public final class VulkanStorageBuffer extends VulkanGpuBuffer {
    private final VulkanDevice device;
    private final long allocation;
    private boolean closed;

    private VulkanStorageBuffer(VulkanDevice device, long buffer, long allocation, long size) {
        super(buffer, GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_COPY_SRC, size);
        this.device = device;
        this.allocation = allocation;
    }

    /** Allocates a zero-filled buffer. */
    public static VulkanStorageBuffer create(String name, long size) {
        VulkanDevice device = VulkanContext.device();
        long aligned = Math.addExact(size, 3L) & ~3L;
        var commands = VulkanContext.commandBuffer();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var bufferInfo = VkBufferCreateInfo.calloc(stack).sType$Default()
                .size(aligned)
                .usage(VK12.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
                    | VK12.VK_BUFFER_USAGE_TRANSFER_DST_BIT
                    | VK12.VK_BUFFER_USAGE_TRANSFER_SRC_BIT)
                .sharingMode(VK12.VK_SHARING_MODE_EXCLUSIVE);
            var allocationInfo = VmaAllocationCreateInfo.calloc(stack)
                .usage(Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            var bufferPointer = stack.callocLong(1);
            var allocationPointer = stack.callocPointer(1);
            VulkanUtils.crashIfFailure(
                device,
                Vma.vmaCreateBuffer(
                    device.vma(), bufferInfo, allocationInfo, bufferPointer, allocationPointer, null
                ),
                "Failed to allocate Photonics storage buffer " + name
            );
            long buffer = bufferPointer.get(0);
            device.instance().debug().setObjectName(
                device.vkDevice(), VK12.VK_OBJECT_TYPE_BUFFER, buffer, () -> name
            );
            VK12.vkCmdFillBuffer(commands, buffer, 0L, VK12.VK_WHOLE_SIZE, 0);
            VulkanCommandEncoder.memoryBarrier(commands, stack);
            return new VulkanStorageBuffer(device, buffer, allocationPointer.get(0), size);
        }
    }

    @Override
    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        device.createCommandEncoder().queueForDestroy(this);
    }

    @Override
    public void destroy() {
        Vma.vmaDestroyBuffer(device.vma(), vkBuffer(), allocation);
    }

    @Override
    public GpuBufferSlice.MappedView map(long offset, long length, boolean read, boolean write) {
        throw new UnsupportedOperationException("Photonics storage buffers are device-local");
    }
}
