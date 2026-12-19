package at.redi2go.photonics.client.rendering.world.buffer;

public interface MemoryOwner {
    void allocate(MemoryManager memoryManager);
    void free(MemoryManager memoryManager);
    boolean update(MemoryManager memoryManager);
    void afterUpload();
    int getSize();
    MemoryRegion getMemory();
}
