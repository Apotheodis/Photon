package at.redi2go.photonics.client.rendering.world.buffer;

import java.nio.ByteBuffer;

/** Uploads a fixed grid of chunk-to-section word offsets. */
public final class SectionGridOwner implements MemoryOwner {
    private final int width;
    private final int height;
    private final int depth;
    private final int[] grid;
    private MemoryRegion memory;

    public SectionGridOwner(MemoryManager memoryManager, int width, int height, int depth) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.grid = new int[width * height * depth];
        memory = memoryManager.allocate(grid.length * Integer.BYTES);
    }

    public void set(int x, int y, int z, int offset) {
        if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) return;
        grid[(y * width + x) * depth + z] = offset;
    }

    public int[] grid() {
        return grid;
    }

    public int get(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= width || y >= height || z >= depth) return 0;
        return grid[(y * width + x) * depth + z];
    }

    @Override
    public void allocate(MemoryManager memoryManager) {
        if (memory != null) memoryManager.free(memory);
        memory = memoryManager.allocate(grid.length * Integer.BYTES);
    }

    @Override
    public boolean update(MemoryManager memoryManager) {
        ByteBuffer buffer = memory.getBuffer();
        buffer.clear();
        for (int value : grid) buffer.putInt(value);
        buffer.position(0);
        memoryManager.queueUpload(this);
        return true;
    }

    @Override
    public void afterUpload() { }

    @Override
    public int getSize() {
        return grid.length * Integer.BYTES;
    }

    @Override
    public MemoryRegion getMemory() {
        return memory;
    }

    @Override
    public void free(MemoryManager memoryManager) {
        if (memory != null) {
            memoryManager.free(memory);
            memory = null;
        }
    }
}
