package at.redi2go.photonics.client.config.lights.predicate;

import java.util.List;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.properties.Property;

public record LightPredicateImpl(BlockState blockState, List<Property<?>> properties, CompoundTag nbt, int priority)
    implements LightPredicate {
    public LightPredicateImpl {
        Objects.requireNonNull(blockState, "blockState");
        Objects.requireNonNull(properties, "properties");
    }

    @Override
    public Block block() {
        return blockState.getBlock();
    }

    @Override
    public boolean test(BlockInWorld inWorld) {
        BlockState state = inWorld.getState();
        if (!state.is(block())) return false;

        for (Property<?> property : properties) {
            if (!blockState.getValue(property).equals(state.getValue(property))) return false;
        }

        if (nbt == null || nbt.isEmpty()) return true;
        BlockEntity entity = inWorld.getEntity();
        return entity != null && TagLightPredicate.isNbtEqual(nbt, entity, inWorld.getLevel());
    }
}
