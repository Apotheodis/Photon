package at.redi2go.photonics.client.rendering.schematics;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.function.Consumer;
import org.joml.Vector3f;

/**
 * Cubic power-of-two block/air data stored in Morton order for voxel traversal.
 * Raw block IDs are retained separately so reset/rebuild never re-encodes
 * already transformed data.
 */
public final class Schematic {
    public static final int UNINITIALIZED = 0;
    public static final int INITIALIZED = 1;
    public static final int OPTIMIZED = 2;
    private final int[] rawData;
    final int[] data;
    final int width;
    final int height;
    final int depth;
    private volatile int state;
    private volatile boolean optimizing;
    private int[] hashVector;

    public Schematic(int width, int height, int depth) {
        this(new int[checkedVolume(width, height, depth)], width, height, depth);
    }

    public Schematic(int[] data, int width, int height, int depth) {
        if (!arePowerOf2Dimensions(width, height, depth)) {
            throw new IllegalArgumentException("Schematic dimensions must be equal powers of two up to 32");
        }
        int volume = checkedVolume(width, height, depth);
        if (data == null || data.length != volume) {
            throw new IllegalArgumentException("Schematic data length must equal its volume");
        }
        this.rawData = data.clone();
        this.data = data.clone();
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.state = UNINITIALIZED;
    }

    public synchronized void initialize() {
        if (state != UNINITIALIZED) throw new IllegalStateException("Schematic is already initialized");
        System.arraycopy(rawData, 0, data, 0, data.length);
        SchematicAlgorithms.setup(this);
        state = INITIALIZED;
    }

    public synchronized CompletableFuture<Void> optimizeThreaded() {
        return optimizeAsync(ForkJoinPool.commonPool());
    }

    public synchronized CompletableFuture<Void> optimizeAsync(Executor executor) {
        Objects.requireNonNull(executor, "executor");
        if (state != INITIALIZED || optimizing) {
            throw new IllegalStateException("Schematic must be initialized and idle before optimization");
        }
        optimizing = true;
        try {
            return CompletableFuture.runAsync(() -> {
                try {
                    SchematicAlgorithms.optimize(this);
                    state = OPTIMIZED;
                } finally {
                    optimizing = false;
                }
            }, executor);
        } catch (RuntimeException failure) {
            optimizing = false;
            throw failure;
        }
    }

    public synchronized void optimize() {
        if (state != INITIALIZED || optimizing) {
            throw new IllegalStateException("Schematic must be initialized and idle before optimization");
        }
        SchematicAlgorithms.optimize(this);
        state = OPTIMIZED;
    }

    public Schematic transform(Consumer<Vector3f> transformer) {
        Objects.requireNonNull(transformer, "transformer");
        Schematic transformed = new Schematic(width, height, depth);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                for (int z = 0; z < depth; z++) {
                    Vector3f point = new Vector3f(x, y, z);
                    transformer.accept(point);
                    if (!Float.isFinite(point.x) || !Float.isFinite(point.y) || !Float.isFinite(point.z)) {
                        throw new IllegalArgumentException("Schematic transform produced a non-finite coordinate");
                    }
                    transformed.setEntry((int) point.x, (int) point.y, (int) point.z, getEntry(x, y, z));
                }
            }
        }
        return transformed;
    }

    public synchronized void reset() {
        if (optimizing) throw new IllegalStateException("Cannot reset a schematic while optimization is running");
        System.arraycopy(rawData, 0, data, 0, data.length);
        hashVector = null;
        state = UNINITIALIZED;
    }

    public void calcRotationHash() {
        if (state != UNINITIALIZED || width != 16) {
            throw new IllegalStateException("Rotation hash requires an uninitialized 16x16x16 schematic");
        }
        int hashX = 0;
        int hashY = 0;
        int hashZ = 0;
        int mask = 32767;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    int valueHash = hash(getUncheckedEntry(x, y, z) - 217138435) & mask;
                    hashX += valueHash * fromCenter(x);
                    hashY += valueHash * fromCenter(y);
                    hashZ += valueHash * fromCenter(z);
                }
            }
        }
        hashVector = new int[] { hashX, hashY, hashZ };
    }

    private static int fromCenter(int value) {
        return (value > 7 ? 1 : 0) + value - 8;
    }

    private static int hash(int value) {
        value = (value >> 16 ^ value) * 73244475;
        value = (value >>> 16 ^ value) * 73244475;
        return value >> 16 ^ value;
    }

    public int getUncheckedEntry(int x, int y, int z) {
        return data[toSchematicIndex(x, y, z)];
    }

    public int getEntry(int x, int y, int z) {
        if (!isInBounds(x, y, z)) return Integer.MAX_VALUE;
        return data[toSchematicIndex(x, y, z)];
    }

    public boolean isInBounds(int x, int y, int z) {
        return x >= 0 && x < width && y >= 0 && y < height && z >= 0 && z < depth;
    }

    public void setEntry(int x, int y, int z, int value) {
        if (state != UNINITIALIZED) {
            throw new IllegalStateException("Block entries can only be changed before initialization or after reset");
        }
        if (!isInBounds(x, y, z)) throw new IndexOutOfBoundsException("Schematic coordinate is out of bounds");
        int index = toSchematicIndex(x, y, z);
        rawData[index] = value;
        data[index] = value;
    }

    public static int expandBits(int value) {
        if (value < 0 || value > 31) throw new IllegalArgumentException("Morton coordinate must be in [0, 31]");
        int expanded = value;
        expanded = (expanded | expanded << 16) & 50331903;
        expanded = (expanded | expanded << 8) & 50393103;
        expanded = (expanded | expanded << 4) & 51130563;
        return (expanded | expanded << 2) & 153391689;
    }

    public static int toSchematicIndex(int x, int y, int z) {
        return expandBits(x) | expandBits(y) << 1 | expandBits(z) << 2;
    }

    public int[] getHashVector() {
        return hashVector == null ? null : hashVector.clone();
    }

    public int getState() { return state; }

    /** Retained for the static empty schematic used by the block registry. */
    public synchronized void setState(int state) {
        if (state < UNINITIALIZED || state > OPTIMIZED) {
            throw new IllegalArgumentException("Unknown schematic state: " + state);
        }
        this.state = state;
    }

    /** Returns the packed Morton-order data used by the GPU upload stage. */
    public int[] getData() { return data; }

    public int[] getRawDataCopy() { return rawData.clone(); }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getDepth() { return depth; }

    public static boolean arePowerOf2Dimensions(int width, int height, int depth) {
        return width == height && height == depth && width <= 32 && isPowerOf2(width);
    }

    private static boolean isPowerOf2(int value) {
        return value > 0 && (value & (value - 1)) == 0;
    }

    private static int checkedVolume(int width, int height, int depth) {
        return Math.multiplyExact(Math.multiplyExact(width, height), depth);
    }
}
