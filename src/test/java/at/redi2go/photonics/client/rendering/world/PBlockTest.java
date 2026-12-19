package at.redi2go.photonics.client.rendering.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import at.redi2go.photonics.client.rendering.schematics.Schematic;
import at.redi2go.photonics.client.rendering.world.buffer.CpuMemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryRegion;
import java.nio.IntBuffer;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

final class PBlockTest {
    @Test
    void packsBlockMetadataAndPreservesCompiledSchematicAcrossColorUpdates() {
        CpuMemoryManager memory = new CpuMemoryManager(PBlock.BYTE_SIZE * 4);
        MemoryRegion reservedSlot = memory.allocate(PBlock.BYTE_SIZE);
        Schematic schematic = new Schematic(16, 16, 16);
        schematic.setEntry(0, 0, 0, 5);
        schematic.initialize();
        schematic.optimize();

        PBlock block = new PBlock(42, () -> schematic);
        block.setEmissionColor(new Vector3f(1.0F, 0.5F, 0.0F));
        block.allocate(memory);

        assertEquals(1, block.getIndex());
        assertTrue(block.update(memory));
        IntBuffer packed = block.getMemory().getBuffer().asIntBuffer();
        assertEquals(42, packed.get(0));
        assertEquals(0x000080ff, packed.get(1));
        assertEquals(-5, packed.get(2));
        assertFalse(block.needsUpdate());

        block.setEmissionColor(new Vector3f(0.0F, 0.0F, 1.0F));
        assertTrue(block.update(memory));
        packed = block.getMemory().getBuffer().asIntBuffer();
        assertEquals(0x00ff0000, packed.get(1));
        assertEquals(-5, packed.get(2));

        block.free(memory);
        memory.free(reservedSlot);
        memory.close();
    }
}
