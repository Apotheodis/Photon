package at.redi2go.photonics.client.rendering.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import at.redi2go.photonics.client.config.lights.BlockLightInfo;
import at.redi2go.photonics.client.config.lights.color.RgbColor;
import at.redi2go.photonics.client.config.lights.predicate.BasicLightPredicate;
import at.redi2go.photonics.client.rendering.world.position.PBlockPos;
import java.nio.IntBuffer;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class LightBinnerTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void compilesAndReusesUnchangedSpatialBins() {
        LightBinner binner = new LightBinner(8, 2, 8, 32);
        PBlockPos offset = new PBlockPos(0, 0, 0);
        LightInstance light = light(4.5F, 4.5F, 4.5F);
        LightInstance[] current = { light };

        binner.remapLights(new LightInstance[0], current, offset);
        IntBuffer first = IntBuffer.allocate(binner.requiredBufferInts());
        binner.compile(current, offset, offset, chunk -> false, first);

        assertEquals(1, first.get(0));
        assertEquals(0, first.get(1));
        assertTrue((binner.currentRegions()[0] & 0x8000) != 0);

        int[] mapping = binner.remapLights(current, current, offset);
        assertEquals(0, mapping[0]);
        IntBuffer second = IntBuffer.allocate(binner.requiredBufferInts());
        binner.compile(current, offset, offset, chunk -> false, second);

        assertEquals(first.get(0), second.get(0));
        assertEquals(first.get(1), second.get(1));
        assertTrue((binner.currentRegions()[0] & 0x8000) != 0);
    }

    @Test
    void changedLightInvalidatesOldAndNewInfluenceRegions() {
        LightBinner binner = new LightBinner(8, 2, 8, 32);
        PBlockPos offset = new PBlockPos(0, 0, 0);
        LightInstance oldLight = light(4.5F, 4.5F, 4.5F);
        LightInstance[] oldLights = { oldLight };
        binner.remapLights(new LightInstance[0], oldLights, offset);
        IntBuffer first = IntBuffer.allocate(binner.requiredBufferInts());
        binner.compile(oldLights, offset, offset, chunk -> false, first);
        assertEquals(1, first.get(0));

        LightInstance movedLight = light(28.5F, 28.5F, 28.5F);
        LightInstance[] moved = { movedLight };
        int[] mapping = binner.remapLights(oldLights, moved, offset);
        assertEquals(-1, mapping[0]);

        IntBuffer second = IntBuffer.allocate(binner.requiredBufferInts());
        binner.compile(moved, offset, offset, chunk -> false, second);
        int farNodeIndex = 3 * (3 * 4 * 4 + 3 * 4 + 3);
        assertEquals(0, second.get(0));
        assertEquals(1, second.get(farNodeIndex));
        assertEquals(0, second.get(farNodeIndex + 1));
    }

    @Test
    void emptyChunksClearTheirNodeCountsAndNegativeOffsetsUseFloorCoordinates() {
        LightBinner binner = new LightBinner(8, 2, 8, 32);
        PBlockPos offset = new PBlockPos(-16, -16, -16);
        LightInstance light = light(-15.5F, -15.5F, -15.5F);
        LightInstance[] current = { light };

        binner.remapLights(new LightInstance[0], current, offset);
        IntBuffer empty = IntBuffer.allocate(binner.requiredBufferInts());
        binner.compile(current, offset, offset, chunk -> true, empty);
        assertEquals(0, empty.get(0));

        binner.remapLights(new LightInstance[0], current, offset);
        IntBuffer populated = IntBuffer.allocate(binner.requiredBufferInts());
        binner.compile(current, offset, offset, chunk -> false, populated);
        assertEquals(1, populated.get(0));
        assertEquals(-1, new PBlockPos(-1, -1, -1).toChunkPos().x);
    }

    private static LightInstance light(float x, float y, float z) {
        BlockLightInfo info = new BlockLightInfo(
            new BasicLightPredicate(Blocks.TORCH, 0),
            new RgbColor(255, 64, 32),
            100.0F,
            4.0F,
            1.0F,
            true,
            true
        );
        return new LightInstance(50, new Vector3f(x, y, z), info);
    }
}
