package at.redi2go.photonics.client.rendering.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import at.redi2go.photonics.client.config.lights.BlockLightInfo;
import at.redi2go.photonics.client.config.lights.color.RgbColor;
import at.redi2go.photonics.client.config.lights.predicate.BasicLightPredicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class LightInstanceTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void snapshotsPositionAndExposesStableBlockKey() {
        Vector3f position = new Vector3f(1.5F, 2.5F, 3.5F);
        BlockLightInfo info = new BlockLightInfo(
            new BasicLightPredicate(Blocks.TORCH, 0),
            new RgbColor(255, 128, 0),
            100.0F,
            12.0F,
            1.0F,
            true,
            true
        );
        LightInstance light = new LightInstance(50, position, info);
        position.set(9.0F, 9.0F, 9.0F);
        light.position().set(8.0F, 8.0F, 8.0F);

        assertEquals(new Vector3f(1.5F, 2.5F, 3.5F), light.position());
        assertEquals(new BlockPos(1, 2, 3).asLong(), light.blockPositionKey());
        assertEquals(50, light.blockId());
    }

    @Test
    void indexCanOnlyBeUnassignedOrNonNegative() {
        BlockLightInfo info = new BlockLightInfo(
            new BasicLightPredicate(Blocks.TORCH, 0),
            new RgbColor(255, 255, 255),
            100.0F,
            8.0F,
            1.0F,
            true,
            true
        );
        LightInstance light = new LightInstance(1, new Vector3f(), info);

        assertEquals(-1, light.index());
        light.setIndex(3);
        assertEquals(3, light.index());
        assertThrows(IllegalArgumentException.class, () -> light.setIndex(-2));
    }
}
