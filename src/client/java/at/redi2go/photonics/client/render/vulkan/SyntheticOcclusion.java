package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.rendering.world.PChunk;

/**
 * Pure fixture for the traced-light occlusion A/B, shared by the runtime self-test
 * and its unit test so the probe cannot silently drift into vacuity.
 *
 * <p>Layout: a dummy slot 0 (the shader treats grid offset 0 as "empty"), chunk 0
 * open at slot 1, chunk 1 with a full 16x16 wall at local x = 4 at slot 2. One light
 * sits at world (2, 8, 8). The traced pass must light chunk 0 and leave chunk 1 dark.
 */
public final class SyntheticOcclusion {
    public static final int GRID = 64;
    public static final int CELLS = GRID * GRID * GRID;

    public static final int DUMMY_SLOT = 0;
    public static final int CHUNK0_SLOT = 1;
    public static final int CHUNK1_SLOT = 2;

    public static final int WALL_LOCAL_X = 4;
    public static final int LIGHT_X = 2, LIGHT_Y = 8, LIGHT_Z = 8;
    public static final float LIGHT_RANGE = 200f;

    // chunk (0,0,0) -> cell (32,32,32); chunk (1,0,0) -> cell (33,32,32)
    public static final int CELL0_X = 32, CELL0_Y = 32, CELL0_Z = 32;
    public static final int CELL1_X = 33, CELL1_Y = 32, CELL1_Z = 32;

    private SyntheticOcclusion() {}

    public static int cellIndex(int cx, int cy, int cz) {
        return (cy * GRID + cx) * GRID + cz;
    }

    /** Block center the shader derives for a cell's x index. */
    public static int sectionCenterBlock(int cellX) {
        return (cellX - 32) * 16 + 8;
    }

    public static int worldX(int chunkX, int localX) {
        return chunkX * 16 + localX;
    }

    public static int[] chunkTable() {
        int[] table = new int[3 * PChunk.VOXEL_COUNT];
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                table[CHUNK1_SLOT * PChunk.VOXEL_COUNT + (y * 16 + WALL_LOCAL_X) * 16 + z] = -1;
            }
        }
        return table;
    }

    public static int[] grid() {
        int[] g = new int[CELLS];
        g[cellIndex(CELL0_X, CELL0_Y, CELL0_Z)] = CHUNK0_SLOT * PChunk.VOXEL_COUNT;
        g[cellIndex(CELL1_X, CELL1_Y, CELL1_Z)] = CHUNK1_SLOT * PChunk.VOXEL_COUNT;
        return g;
    }

    public static float[] light() {
        return new float[] { LIGHT_X, LIGHT_Y, LIGHT_Z, LIGHT_RANGE };
    }
}