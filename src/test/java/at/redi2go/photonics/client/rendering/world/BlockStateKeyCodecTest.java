package at.redi2go.photonics.client.rendering.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class BlockStateKeyCodecTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void encodesAndDecodesBlockStatePropertiesDeterministically() {
        BlockState state = Blocks.OAK_LOG.defaultBlockState()
            .setValue(BlockStateProperties.AXIS, Direction.Axis.X);

        String encoded = BlockStateKeyCodec.encode(state);

        assertEquals("oak_log-axis_x", encoded);
        assertEquals(state, BlockStateKeyCodec.decode(encoded));
        assertNull(BlockStateKeyCodec.decode("missing_block"));
    }

    @Test
    void normalizesNoteBlocksAndExcludesVanillaRenderedStates() {
        BlockState note = Blocks.NOTE_BLOCK.defaultBlockState();
        assertEquals(Blocks.NOTE_BLOCK.defaultBlockState(),
            BlockStateKeyCodec.cleanUp(note, false));

        assertNull(BlockStateKeyCodec.cleanUp(Blocks.AIR.defaultBlockState(), true));
        assertNull(BlockStateKeyCodec.cleanUp(Blocks.WATER.defaultBlockState(), false));
        assertEquals(Blocks.WATER.defaultBlockState(),
            BlockStateKeyCodec.cleanUp(Blocks.WATER.defaultBlockState(), true));
    }
}
