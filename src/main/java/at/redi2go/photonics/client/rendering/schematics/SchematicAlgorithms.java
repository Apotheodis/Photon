package at.redi2go.photonics.client.rendering.schematics;

/** CPU-side air-region packing and greedy rectangular-prism optimization. */
public final class SchematicAlgorithms {
    private SchematicAlgorithms() {
    }

    public static boolean canOcclude(Schematic schematic) {
        for (int z = 0; z < schematic.getDepth(); z++) {
            for (int y = 0; y < schematic.getHeight(); y++) {
                if (AirEntry.isAirEntry(schematic.getUncheckedEntry(0, y, z))
                    || AirEntry.isAirEntry(schematic.getUncheckedEntry(schematic.getWidth() - 1, y, z))) {
                    return false;
                }
            }
        }
        for (int z = 0; z < schematic.getDepth(); z++) {
            for (int x = 0; x < schematic.getWidth(); x++) {
                if (AirEntry.isAirEntry(schematic.getUncheckedEntry(x, 0, z))
                    || AirEntry.isAirEntry(schematic.getUncheckedEntry(x, schematic.getHeight() - 1, z))) {
                    return false;
                }
            }
        }
        for (int y = 0; y < schematic.getHeight(); y++) {
            for (int x = 0; x < schematic.getWidth(); x++) {
                if (AirEntry.isAirEntry(schematic.getUncheckedEntry(x, y, 0))
                    || AirEntry.isAirEntry(schematic.getUncheckedEntry(x, y, schematic.getDepth() - 1))) {
                    return false;
                }
            }
        }
        return true;
    }

    static void setup(Schematic schematic) {
        for (int x = 0; x < schematic.getWidth(); x++) {
            for (int y = 0; y < schematic.getHeight(); y++) {
                for (int z = 0; z < schematic.getDepth(); z++) {
                    int index = Schematic.toSchematicIndex(x, y, z);
                    int blockId = schematic.data[index];
                    if (blockId < 0) {
                        throw new IllegalArgumentException("Raw schematic block IDs must not be negative");
                    }
                    schematic.data[index] = blockId != 0
                        ? AirEntry.toData(blockId)
                        : AirEntry.toAirEntry(x, y, z, x + 1, y + 1, z + 1);
                }
            }
        }
    }

    /** Sequential traversal avoids races between adjacent X slices during merging. */
    static void optimize(Schematic schematic) {
        for (int x = 0; x < schematic.getWidth(); x++) {
            for (int y = 0; y < schematic.getHeight(); y++) {
                for (int z = 0; z < schematic.getDepth(); z++) {
                    int entry = schematic.getUncheckedEntry(x, y, z);
                    if (AirEntry.isAirEntry(entry)) {
                        schematic.data[Schematic.toSchematicIndex(x, y, z)] =
                            mergeNeighbours(schematic, entry);
                    }
                }
            }
        }
    }

    private static int mergeNeighbours(Schematic schematic, int entry) {
        int startX = AirEntry.getX1(entry);
        int startY = AirEntry.getY1(entry);
        int startZ = AirEntry.getZ1(entry);
        int endX = AirEntry.getX2(entry);
        int endY = AirEntry.getY2(entry);
        int endZ = AirEntry.getZ2(entry);
        boolean north = true, south = true, east = true, west = true, top = true, bottom = true;
        boolean merged;
        do {
            merged = false;
            if (north && canMergeNorthSouth(schematic, startX, startY, endZ, endX, endY)) {
                endZ++;
                merged = true;
            } else north = false;
            if (south && canMergeNorthSouth(schematic, startX, startY, startZ - 1, endX, endY)) {
                startZ--;
                merged = true;
            } else south = false;
            if (east && canMergeEastWest(schematic, endX, startY, startZ, endY, endZ)) {
                endX++;
                merged = true;
            } else east = false;
            if (west && canMergeEastWest(schematic, startX - 1, startY, startZ, endY, endZ)) {
                startX--;
                merged = true;
            } else west = false;
            if (top && canMergeTopBottom(schematic, startX, endY, startZ, endX, endZ)) {
                endY++;
                merged = true;
            } else top = false;
            if (bottom && canMergeTopBottom(schematic, startX, startY - 1, startZ, endX, endZ)) {
                startY--;
                merged = true;
            } else bottom = false;
        } while (merged && surfaceArea(startX, startY, startZ, endX, endY, endZ) < 300);

        return AirEntry.toAirEntry(startX, startY, startZ, endX, endY, endZ);
    }

    private static boolean canMergeEastWest(
        Schematic schematic, int x, int startY, int startZ, int endY, int endZ
    ) {
        if (!schematic.isInBounds(x, startY, startZ)) return false;
        for (int y = startY; y < endY; y++) {
            for (int z = startZ; z < endZ; z++) {
                if (AirEntry.isData(schematic.getUncheckedEntry(x, y, z))) return false;
            }
        }
        return true;
    }

    private static boolean canMergeNorthSouth(
        Schematic schematic, int startX, int startY, int z, int endX, int endY
    ) {
        if (!schematic.isInBounds(startX, startY, z)) return false;
        for (int x = startX; x < endX; x++) {
            for (int y = startY; y < endY; y++) {
                if (AirEntry.isData(schematic.getUncheckedEntry(x, y, z))) return false;
            }
        }
        return true;
    }

    private static boolean canMergeTopBottom(
        Schematic schematic, int startX, int y, int startZ, int endX, int endZ
    ) {
        if (!schematic.isInBounds(startX, y, startZ)) return false;
        for (int x = startX; x < endX; x++) {
            for (int z = startZ; z < endZ; z++) {
                if (AirEntry.isData(schematic.getUncheckedEntry(x, y, z))) return false;
            }
        }
        return true;
    }

    private static int surfaceArea(int x1, int y1, int z1, int x2, int y2, int z2) {
        int dx = x2 - x1;
        int dy = y2 - y1;
        int dz = z2 - z1;
        return 2 * (dx * dy + dx * dz + dy * dz);
    }
}
