package at.redi2go.photonics.client.config.lights.predicate;

import java.util.Objects;
import net.minecraft.commands.arguments.blocks.BlockStateParser.BlockResult;
import net.minecraft.commands.arguments.blocks.BlockStateParser.TagResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

public record BasicLightPredicate(Block block, int priority) implements LightPredicate {
    public BasicLightPredicate {
        Objects.requireNonNull(block, "block");
    }

    @Override
    public boolean test(BlockInWorld inWorld) {
        return inWorld.getState().is(block);
    }

    public static boolean isBasic(BlockResult result) {
        return result.properties().isEmpty() && (result.nbt() == null || result.nbt().isEmpty());
    }

    public static boolean isBasic(TagResult result) {
        return result.vagueProperties().isEmpty() && (result.nbt() == null || result.nbt().isEmpty());
    }
}
