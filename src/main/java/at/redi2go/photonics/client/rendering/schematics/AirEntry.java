package at.redi2go.photonics.client.rendering.schematics;

/** Bit-packed bounds for an air region in a Morton-indexed schematic. */
public final class AirEntry {
    private static final int MAX_COORDINATE = 32;

    private AirEntry() {
    }

    /** Zero is a valid air entry for the voxel at the origin. */
    public static boolean isAirEntry(int value) {
        return value >= 0 && value != Integer.MAX_VALUE;
    }

    /** Solid block data is negative; MAX_VALUE is the out-of-bounds sentinel. */
    public static boolean isData(int value) {
        return value < 0 || value == Integer.MAX_VALUE;
    }

    public static int toData(int data) {
        if (data < 0) throw new IllegalArgumentException("Block data must be non-negative");
        return -data;
    }

    public static int fromData(int data) {
        if (data > 0) throw new IllegalArgumentException("Encoded block data must be non-positive");
        return -data;
    }

    public static int toAirEntry(int x1, int y1, int z1, int x2, int y2, int z2) {
        validateRange(x1, x2);
        validateRange(y1, y2);
        validateRange(z1, z2);
        return x1 | y1 << 5 | z1 << 10
            | (x2 - 1) << 15 | (y2 - 1) << 20 | (z2 - 1) << 25;
    }

    public static int getX1(int value) { requireAirEntry(value); return value & 31; }
    public static int getY1(int value) { requireAirEntry(value); return value >>> 5 & 31; }
    public static int getZ1(int value) { requireAirEntry(value); return value >>> 10 & 31; }
    public static int getX2(int value) { requireAirEntry(value); return (value >>> 15 & 31) + 1; }
    public static int getY2(int value) { requireAirEntry(value); return (value >>> 20 & 31) + 1; }
    public static int getZ2(int value) { requireAirEntry(value); return (value >>> 25 & 31) + 1; }

    private static void validateRange(int start, int end) {
        if (start < 0 || end > MAX_COORDINATE || start >= end) {
            throw new IllegalArgumentException("Air-entry bounds must satisfy 0 <= start < end <= 32");
        }
    }

    private static void requireAirEntry(int value) {
        if (!isAirEntry(value)) throw new IllegalArgumentException("Value is not an air entry: " + value);
    }
}
