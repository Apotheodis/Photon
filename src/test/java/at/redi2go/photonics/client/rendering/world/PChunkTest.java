package at.redi2go.photonics.client.rendering.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import at.redi2go.photonics.client.rendering.schematics.AirEntry;
import at.redi2go.photonics.client.rendering.schematics.Schematic;
import at.redi2go.photonics.client.rendering.world.buffer.CpuMemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryRegion;
import java.nio.IntBuffer;
import org.junit.jupiter.api.Test;

final class PChunkTest {
    @Test
    void packsBlockPointersTracksReferencesAndSupportsEditsAfterOptimization() {
        CpuMemoryManager memory = new CpuMemoryManager(
            PBlock.BYTE_SIZE * 4 + PChunk.VOXEL_COUNT * Integer.BYTES
        );
        MemoryRegion reservedSlot = memory.allocate(PBlock.BYTE_SIZE);

        Schematic blockSchematic = new Schematic(16, 16, 16);
        blockSchematic.initialize();
        blockSchematic.optimize();
        PBlock block = new PBlock(7, () -> blockSchematic);
        block.allocate(memory);

        PChunk chunk = new PChunk();
        assertTrue(chunk.isEmpty());
        chunk.allocate(memory);
        chunk.set(0, 0, 0, block, 10);
        chunk.set(1, 0, 0, block, -1);

        assertEquals(2, chunk.getBlockReferenceCount(block));
        assertFalse(chunk.isEmpty());
        assertTrue(block.isUsed());
        assertTrue(chunk.update(memory));

        IntBuffer packed = chunk.getMemory().getBuffer().asIntBuffer();
        assertEquals(-((10 << 13) | 1), packed.get(0));
        assertEquals(-1, packed.get(1));
        assertFalse(chunk.isDirty());

        chunk.set(0, 0, 0, null, -1);
        assertEquals(1, chunk.getBlockReferenceCount(block));
        assertTrue(chunk.isDirty());
        assertTrue(chunk.update(memory));

        packed = chunk.getMemory().getBuffer().asIntBuffer();
        assertTrue(AirEntry.isAirEntry(packed.get(0)));
        assertEquals(-1, packed.get(1));

        chunk.freeBlocks();
        assertTrue(chunk.isEmpty());
        assertFalse(block.isUsed());
        assertTrue(chunk.isDirty());
        assertTrue(chunk.update(memory));
        packed = chunk.getMemory().getBuffer().asIntBuffer();
        for (int i = 0; i < PChunk.VOXEL_COUNT; i++) {
            assertTrue(AirEntry.isAirEntry(packed.get(i)));
        }
        chunk.free(memory);
        block.free(memory);
        memory.free(reservedSlot);
        memory.close();
    }

    @Test
    void uploadCompletionDoesNotClearEditsMadeAfterStaging() {
        CpuMemoryManager memory = new CpuMemoryManager(
            PBlock.BYTE_SIZE * 3 + PChunk.VOXEL_COUNT * Integer.BYTES,
            (offset, data) -> { }
        );
        MemoryRegion reservedSlot = memory.allocate(PBlock.BYTE_SIZE);
        PBlock block = new PBlock(9, () -> {
            Schematic schematic = new Schematic(16, 16, 16);
            schematic.initialize();
            schematic.optimize();
            return schematic;
        });
        block.allocate(memory);
        PChunk chunk = new PChunk();
        chunk.allocate(memory);

        chunk.set(0, 0, 0, block, -1);
        chunk.update(memory);
        chunk.set(0, 0, 0, null, -1);
        memory.upload();

        assertTrue(chunk.isDirty());
        chunk.freeBlocks();
        chunk.free(memory);
        block.free(memory);
        memory.free(reservedSlot);
        memory.close();
    }

    @Test
    void updateExpandsEveryVoxelWithItsBlockIndexAndSkyBrightness() {
        CpuMemoryManager memory = new CpuMemoryManager(
            PBlock.BYTE_SIZE * 2 + PChunk.VOXEL_COUNT * Integer.BYTES
        );
        MemoryRegion reservedSlot = memory.allocate(PBlock.BYTE_SIZE);
        Schematic blockSchematic = new Schematic(16, 16, 16);
        blockSchematic.initialize();
        blockSchematic.optimize();
        PBlock block = new PBlock(7, () -> blockSchematic);
        block.allocate(memory);

        PChunk chunk = new PChunk();
        chunk.allocate(memory);
        chunk.set(0, 0, 0, block, 10);
        chunk.set(15, 15, 15, block, 10);
        chunk.set(5, 3, 7, null, -1);
        assertTrue(chunk.update(memory));

        IntBuffer packed = chunk.getMemory().getBuffer().asIntBuffer();
        int v0 = Schematic.toSchematicIndex(0, 0, 0);
        int v1 = Schematic.toSchematicIndex(15, 15, 15);
        int v2 = Schematic.toSchematicIndex(5, 3, 7);
        int blockIndex = block.getMemory().begin / PBlock.BYTE_SIZE;
        assertEquals(-((10 << 13) | blockIndex), packed.get(v0), "voxel 0,0,0 carries the block");
        assertEquals(-((10 << 13) | blockIndex), packed.get(v1), "voxel 15,15,15");
        assertTrue(AirEntry.isAirEntry(packed.get(v2)), "air voxel at (5,3,7)");

        chunk.freeBlocks();
        chunk.update(memory);
        packed = chunk.getMemory().getBuffer().asIntBuffer();
        for (int i = 0; i < PChunk.VOXEL_COUNT; i++) {
            assertTrue(AirEntry.isAirEntry(packed.get(i)), "voxel " + i + " is air after free");
        }
        assertTrue(chunk.isEmpty());
        chunk.free(memory);
        block.free(memory);
        memory.free(reservedSlot);
        memory.close();
    }


}
