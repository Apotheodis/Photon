package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.rendering.schematics.Schematic;
import at.redi2go.photonics.client.rendering.schematics.SchematicAlgorithms;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryOwner;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryRegion;
import java.nio.IntBuffer;
import java.util.Objects;
import java.util.function.Supplier;
import org.joml.Vector3f;

/** CPU-side block descriptor and staging-memory owner for one compiled block. */
public final class PBlock implements MemoryOwner {
    public static int numAllocated;
    public static final int BLOCK_SIZE = 16;
    public static final int INT_SIZE = 4;
    public static final int SCHEMATIC_SIZE = BLOCK_SIZE * BLOCK_SIZE * BLOCK_SIZE * INT_SIZE;
    public static final int BYTE_SIZE = 2 * INT_SIZE + SCHEMATIC_SIZE;

    public final int blockId;
    public volatile int emissionColor;
    public volatile boolean canOcclude;

    private volatile Supplier<Schematic> compiledSchematicSupplier;
    private final int[] compiledSchematicData = new int[BLOCK_SIZE * BLOCK_SIZE * BLOCK_SIZE];
    private Schematic lastSchematic;
    private boolean hasCompiledSchematic;
    private MemoryRegion blockMemory;
    private int timesUsed;
    private volatile boolean needsUpdate;

    public PBlock(int blockId, Supplier<Schematic> compiledSchematicSupplier) {
        this.blockId = blockId;
        this.compiledSchematicSupplier = Objects.requireNonNull(
            compiledSchematicSupplier, "compiledSchematicSupplier"
        );
    }

    public synchronized boolean needsUpdate() {
        return needsUpdate;
    }

    public synchronized boolean isUsed() {
        return timesUsed > 0;
    }

    public synchronized void changeTimesUsed(int delta) {
        long updated = (long) timesUsed + delta;
        timesUsed = (int) Math.max(0, Math.min(Integer.MAX_VALUE, updated));
    }

    public synchronized boolean isAllocated() {
        return blockMemory != null;
    }

    @Override
    public synchronized void allocate(MemoryManager memoryManager) {
        Objects.requireNonNull(memoryManager, "memoryManager");
        if (blockMemory != null) return;
        blockMemory = memoryManager.allocate(getSize());
        needsUpdate = true;
        synchronized (PBlock.class) {
            numAllocated++;
        }
    }

    @Override
    public synchronized void free(MemoryManager memoryManager) {
        Objects.requireNonNull(memoryManager, "memoryManager");
        if (blockMemory == null) return;
        memoryManager.free(blockMemory);
        blockMemory = null;
        needsUpdate = true;
        synchronized (PBlock.class) {
            numAllocated = Math.max(0, numAllocated - 1);
        }
    }

    @Override
    public synchronized boolean update(MemoryManager memoryManager) {
        Objects.requireNonNull(memoryManager, "memoryManager");
        if (!needsUpdate) return false;
        if (blockMemory == null) throw new IllegalStateException("Cannot update an unallocated block");

        Supplier<Schematic> supplier = compiledSchematicSupplier;
        if (supplier != null) {
            Schematic schematic = supplier.get();
            if (schematic == null) {
                throw new IllegalStateException("Compiled block schematic supplier returned null");
            }
            if (schematic.getState() == Schematic.UNINITIALIZED) {
                throw new IllegalStateException("Compiled block schematic must be initialized before upload");
            }
            lastSchematic = schematic;
            int[] data = schematic.getData();
            if (data.length != compiledSchematicData.length) {
                throw new IllegalStateException("Compiled block schematic must contain exactly 16^3 entries");
            }
            System.arraycopy(data, 0, compiledSchematicData, 0, data.length);
            hasCompiledSchematic = true;
            canOcclude = SchematicAlgorithms.canOcclude(schematic);
        }

        IntBuffer output = blockMemory.getBuffer().asIntBuffer();
        output.put(blockId);
        output.put(emissionColor);
        if (hasCompiledSchematic) output.put(compiledSchematicData);
        else for (int i = 0; i < compiledSchematicData.length; i++) output.put(0);

        compiledSchematicSupplier = null;
        needsUpdate = false;
        memoryManager.queueUploadPriority(this);
        return true;
    }

    @Override public void afterUpload() { }
    @Override public int getSize() { return BYTE_SIZE; }

    @Override
    public synchronized MemoryRegion getMemory() {
        return blockMemory;
    }

    /** Absolute block index in the shared storage-buffer arena; slot zero is reserved. */
    public synchronized int getIndex() {
        if (blockMemory == null) throw new IllegalStateException("Block is not allocated");
        return blockMemory.begin / BYTE_SIZE;
    }

    public synchronized void setCompiledSchematicSupplier(Supplier<Schematic> supplier) {
        compiledSchematicSupplier = supplier;
        needsUpdate = true;
    }

    /** The last schematic that was applied, or null if only a supplier is pending. */
    public synchronized Schematic getCompiledSchematic() {
        if (lastSchematic != null) return lastSchematic;
        Supplier<Schematic> supplier = compiledSchematicSupplier;
        return supplier == null ? null : supplier.get();
    }

    public synchronized void setEmissionColor(Vector3f color) {
        Objects.requireNonNull(color, "color");
        if (!Float.isFinite(color.x) || !Float.isFinite(color.y) || !Float.isFinite(color.z)) {
            throw new IllegalArgumentException("Emission color components must be finite");
        }
        int red = packUnorm8(color.x);
        int green = packUnorm8(color.y);
        int blue = packUnorm8(color.z);
        emissionColor = red | green << 8 | blue << 16;
        needsUpdate = true;
    }

    private static int packUnorm8(float value) {
        return Math.round(Math.max(0.0F, Math.min(1.0F, value)) * 255.0F);
    }
}
