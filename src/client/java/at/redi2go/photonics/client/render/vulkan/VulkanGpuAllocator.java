package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.render.GpuAllocator;
import at.redi2go.photonics.client.render.IrisMemoryManager;
import at.redi2go.photonics.client.render.RendererLifecycle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.util.Objects;
import org.lwjgl.system.MemoryUtil;

/** Allocates Photonics resources directly on Minecraft's Vulkan device. */
public final class VulkanGpuAllocator implements GpuAllocator {
    private final RendererLifecycle lifecycle;

    public VulkanGpuAllocator(RendererLifecycle lifecycle) {
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
    }

    @Override
    public GpuBuffer createStorageBuffer(String name, long size, byte[] initialData) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("GPU resource name must not be blank");
        if (size < 1) throw new IllegalArgumentException("Storage buffer size must be positive");
        if (initialData != null && initialData.length > size) {
            throw new IllegalArgumentException("Initial storage buffer data exceeds allocation size");
        }

        lifecycle.assertCanOwnResources();
        VulkanStorageBuffer buffer = VulkanStorageBuffer.create(name, size);
        lifecycle.own(() -> buffer.close());
        if (initialData != null && initialData.length > 0) {
            var data = MemoryUtil.memAlloc(initialData.length);
            try {
                data.put(initialData).flip();
                RenderSystem.getDevice().createCommandEncoder()
                    .writeToBuffer(buffer.slice(0, initialData.length), data);
            } finally {
                MemoryUtil.memFree(data);
            }
        }
        return buffer;
    }

    @Override
    public IrisMemoryManager createMemoryManager(String name, int byteCapacity) {
        return lifecycle.own(new IrisMemoryManager(createStorageBuffer(name, byteCapacity, null)));
    }
}
