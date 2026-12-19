package at.redi2go.photonics.client.rendering.world.buffer;

public interface MemoryManager extends AutoCloseable {
    int getCapacity();
    MemoryRegion allocate(int byteSize);
    MemoryManager allocateRegion(int byteSize);
    boolean upload();
    void queueUpload(MemoryOwner owner);
    void queueUploadPriority(MemoryOwner owner);
    void free(MemoryRegion region);
    @Override void close();
}
