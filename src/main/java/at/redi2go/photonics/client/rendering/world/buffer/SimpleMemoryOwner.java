package at.redi2go.photonics.client.rendering.world.buffer;

/** A fixed-size memory owner with no per-upload data mutation. */
public final class SimpleMemoryOwner implements MemoryOwner {
    private MemoryRegion memory;
    private final int size;

    public SimpleMemoryOwner(MemoryManager memoryManager, int size) {
        if (size <= 0) throw new IllegalArgumentException("Memory owner size must be positive");
        this.size = size;
        allocate(memoryManager);
    }

    @Override
    public void allocate(MemoryManager memoryManager) {
        if (memory != null) free(memoryManager);
        memory = memoryManager.allocate(size);
    }

    @Override
    public void free(MemoryManager memoryManager) {
        if (memory != null) {
            memoryManager.free(memory);
            memory = null;
        }
    }

    @Override public boolean update(MemoryManager memoryManager) { return false; }
    @Override public void afterUpload() { }
    @Override public int getSize() { return size; }
    @Override public MemoryRegion getMemory() { return memory; }
}
