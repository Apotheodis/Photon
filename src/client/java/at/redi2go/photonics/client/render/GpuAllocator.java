package at.redi2go.photonics.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;

/**
 * Allocates Photonics-owned storage buffers. The registries depend on this
 * rather than on a shader engine, so they work under Iris, Vitrail, or neither.
 */
public interface GpuAllocator {
    GpuBuffer createStorageBuffer(String name, long size, byte[] initialData);

    IrisMemoryManager createMemoryManager(String name, int byteCapacity);
}
