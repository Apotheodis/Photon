package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.rendering.schematics.Schematic;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryOwner;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryRegion;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.world.level.block.state.BlockState;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Objects;

/** CPU-side chunk voxel table and staging-memory owner. */
public final class PChunk implements MemoryOwner {
    public static final int CHUNK_SIZE = 16;
    public static final int VOXEL_COUNT = CHUNK_SIZE * CHUNK_SIZE * CHUNK_SIZE;
    public static int loaded;

    private final Schematic schematic = new Schematic(CHUNK_SIZE, CHUNK_SIZE, CHUNK_SIZE);
    private final PBlock[] blockAt = new PBlock[VOXEL_COUNT];
    /** Sky brightness per voxel, indexed the same way as the schematic. */
    private final byte[] voxelSky = new byte[VOXEL_COUNT];
    private final Object2IntMap<PBlock> blocks = new Object2IntOpenHashMap<>();
    private MemoryRegion chunkMemory;
    private boolean dirty = true;

    public synchronized void freeBlocks() {
        for (Object2IntMap.Entry<PBlock> entry : blocks.object2IntEntrySet()) {
            entry.getKey().changeTimesUsed(-entry.getIntValue());
        }
        blocks.clear();
        Arrays.fill(blockAt, null);
        Arrays.fill(voxelSky, (byte) -1);
        if (schematic.getState() != Schematic.UNINITIALIZED) schematic.reset();
        for (int x = 0; x < CHUNK_SIZE; x++) {
            for (int y = 0; y < CHUNK_SIZE; y++) {
                for (int z = 0; z < CHUNK_SIZE; z++) {
                    schematic.setEntry(x, y, z, 0);
                }
            }
        }
        dirty = true;
    }

    public synchronized void set(int x, int y, int z, PBlock block, int skyBrightness) {
        voxelSky[Schematic.toSchematicIndex(x, y, z)] = (byte) skyBrightness;
        if (!schematic.isInBounds(x, y, z)) {
            throw new IndexOutOfBoundsException("Chunk voxel coordinate is out of bounds");
        }
        if (skyBrightness < -1 || skyBrightness > 15) {
            throw new IllegalArgumentException("Sky brightness must be -1 or in [0, 15]");
        }

        int voxelIndex = Schematic.toSchematicIndex(x, y, z);
        PBlock previous = blockAt[voxelIndex];
        int value = 0;

        if (block != null) {
            MemoryRegion blockMemory = block.getMemory();
            if (blockMemory == null) {
                throw new IllegalStateException("Block must be allocated before it is inserted into a chunk");
            }
            if (blockMemory.begin % PBlock.BYTE_SIZE != 0) {
                throw new IllegalArgumentException("Block memory must be aligned to its record size");
            }
            int blockIndex = blockMemory.begin / PBlock.BYTE_SIZE;
            if (blockIndex < 1 || blockIndex > 8191) {
                throw new IllegalArgumentException("Block index must fit the 13-bit non-zero chunk field");
            }
            value = blockIndex;
            if (skyBrightness != -1) value |= skyBrightness << 13;
        }

        if (previous != block) {
            if (previous != null) decrementBlockUse(previous);
            if (block != null) {
                block.changeTimesUsed(1);
                blocks.put(block, blocks.getInt(block) + 1);
            }
            blockAt[voxelIndex] = block;
        }

        dirty = true;
    }

    private void decrementBlockUse(PBlock block) {
        block.changeTimesUsed(-1);
        int count = blocks.getInt(block) - 1;
        if (count <= 0) blocks.removeInt(block);
        else blocks.put(block, count);
    }

    @Override
    public synchronized void allocate(MemoryManager memoryManager) {
        Objects.requireNonNull(memoryManager, "memoryManager");
        if (chunkMemory != null) throw new IllegalStateException("Chunk is already allocated");
        chunkMemory = memoryManager.allocate(getSize());
        synchronized (PChunk.class) {
            loaded++;
        }
    }

    @Override
    public synchronized void free(MemoryManager memoryManager) {
        Objects.requireNonNull(memoryManager, "memoryManager");
        if (chunkMemory == null) return;
        memoryManager.free(chunkMemory);
        chunkMemory = null;
        synchronized (PChunk.class) {
            loaded = Math.max(0, loaded - 1);
        }
    }

    @Override
    public synchronized boolean update(MemoryManager memoryManager) {
        Objects.requireNonNull(memoryManager, "memoryManager");
        if (!dirty) return false;
        if (chunkMemory == null) throw new IllegalStateException("Cannot update an unallocated chunk");

        // Expand the per-voxel grid into the block-index layout the shader reads.
        schematic.reset();
        for (int i = 0; i < VOXEL_COUNT; i++) {
            PBlock block = blockAt[i];
            int value = 0;
            if (block != null) {
                MemoryRegion blockMemory = block.getMemory();
                if (blockMemory == null) {
                    value = 0;
                } else {
                    int blockIndex = blockMemory.begin / PBlock.BYTE_SIZE;
                    if (blockIndex >= 1 && blockIndex <= 8191) {
                        value = blockIndex;
                        int sky = voxelSky[i] & 0xFF;
                        if (sky >= 0 && sky <= 15) value |= sky << 13;
                    }
                }
            }
            schematic.setEntry(i % PChunk.CHUNK_SIZE, (i / PChunk.CHUNK_SIZE) % PChunk.CHUNK_SIZE, i / (PChunk.CHUNK_SIZE * PChunk.CHUNK_SIZE), value);
        }
        schematic.initialize();
        // No schematic optimisation: it merges runs of identical air, which would
        // destroy the per-voxel block layout the tracer reads.
        int[] packed = schematic.getData();
        if (packed.length != VOXEL_COUNT) {
            throw new IllegalStateException("Chunk schematic must contain exactly 16^3 entries");
        }
        IntBuffer output = chunkMemory.getBuffer().asIntBuffer();
        output.put(packed);
        memoryManager.queueUpload(this);
        dirty = false;
        return true;
    }

    @Override
    public void afterUpload() {
        // update() marks the staged snapshot clean; later set() calls must stay dirty.
    }

    public synchronized boolean isDirty() {
        return dirty;
    }

    public synchronized int getBlockReferenceCount(PBlock block) {
        return blocks.getInt(block);
    }

    public synchronized boolean isEmpty() {
        return blocks.isEmpty();
    }

    @Override public int getSize() { return VOXEL_COUNT * Integer.BYTES; }

    @Override
    public synchronized MemoryRegion getMemory() {
        return chunkMemory;
    }
}
