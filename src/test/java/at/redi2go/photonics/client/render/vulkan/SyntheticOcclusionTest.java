package at.redi2go.photonics.client.render.vulkan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import at.redi2go.photonics.client.rendering.world.PChunk;
import org.junit.jupiter.api.Test;

/**
 * Guards the synthetic occlusion fixture and the coordinate mapping the traced-light
 * shader relies on. This runs headless in CI; the shader itself needs a GPU runtime.
 */
final class SyntheticOcclusionTest {

    @Test
    void fixtureBuildsAWallOnlyInChunkOne() {
        int[] table = SyntheticOcclusion.chunkTable();
        assertEquals(3 * PChunk.VOXEL_COUNT, table.length);

        // chunk 0 (slot 1) is entirely air
        for (int i = 0; i < PChunk.VOXEL_COUNT; i++) {
            assertEquals(0, table[1 * PChunk.VOXEL_COUNT + i], "chunk 0 must be air");
        }

        // chunk 1 (slot 2) has a wall exactly on local x = 4 for every y,z
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                int wall = 2 * PChunk.VOXEL_COUNT + (y * 16 + 4) * 16 + z;
                assertEquals(-1, table[wall], "wall missing at y=" + y + " z=" + z);
                // neighbours on either side of the wall are air
                if (4 > 0) assertEquals(0, table[2 * PChunk.VOXEL_COUNT + (y * 16 + 3) * 16 + z], "left neighbour not air y=" + y);
                if (4 < 15) assertEquals(0, table[2 * PChunk.VOXEL_COUNT + (y * 16 + 5) * 16 + z], "right neighbour not air y=" + y);
            }
        }
    }

    @Test
    void gridPointsToNonZeroSlotsSoTheEmptySentinelIsFree() {
        int[] grid = SyntheticOcclusion.grid();
        int open = SyntheticOcclusion.cellIndex(32, 32, 32);
        int walled = SyntheticOcclusion.cellIndex(33, 32, 32);

        assertNotEquals(0, grid[open], "chunk 0 offset 0 would be read as empty by the shader");
        assertNotEquals(0, grid[walled], "chunk 1 offset 0 would be read as empty by the shader");
        assertEquals(SyntheticOcclusion.CHUNK0_SLOT * PChunk.VOXEL_COUNT, grid[open]);
        assertEquals(SyntheticOcclusion.CHUNK1_SLOT * PChunk.VOXEL_COUNT, grid[walled]);

        // every other cell is empty
        int nonZero = 0;
        for (int v : grid) if (v != 0) nonZero++;
        assertEquals(2, nonZero, "only the two fixture cells should be populated");
    }

    @Test
    void cellCentersAndWallGeometryMakeOcclusionDeterministic() {
        assertEquals(8, SyntheticOcclusion.sectionCenterBlock(32), "chunk 0 center");
        assertEquals(24, SyntheticOcclusion.sectionCenterBlock(33), "chunk 1 center");

        int wallWorldX = SyntheticOcclusion.worldX(1, SyntheticOcclusion.WALL_LOCAL_X);
        assertEquals(20, wallWorldX);

        // chunk 1 marches from center 24 toward light 2 and crosses the wall at 20
        assertTrue(SyntheticOcclusion.LIGHT_X < wallWorldX && wallWorldX < 24,
            "wall must sit between chunk 1 center and the light");
        // chunk 0 marches from center 8 toward light 2 and never reaches the wall at 20
        assertTrue(wallWorldX > 8, "wall must be behind chunk 0, not in its path");
    }

    @Test
    void cellIndexMatchesTheShaderLayout() {
        assertEquals((32 * 64 + 32) * 64 + 32, SyntheticOcclusion.cellIndex(32, 32, 32));
        assertEquals((32 * 64 + 33) * 64 + 32, SyntheticOcclusion.cellIndex(33, 32, 32));
        assertEquals(SyntheticOcclusion.CELLS, SyntheticOcclusion.GRID * SyntheticOcclusion.GRID * SyntheticOcclusion.GRID);
    }
}