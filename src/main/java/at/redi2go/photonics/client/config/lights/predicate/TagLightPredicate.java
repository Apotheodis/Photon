package at.redi2go.photonics.client.config.lights.predicate;

import java.util.Map;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.properties.Property;

public record TagLightPredicate(Block block, CompoundTag nbt, Map<String, String> vagueProperties, int priority)
    implements LightPredicate {
    public TagLightPredicate {
        Objects.requireNonNull(block, "block");
        Objects.requireNonNull(vagueProperties, "vagueProperties");
    }

    @Override
    public boolean test(BlockInWorld inWorld) {
        BlockState state = inWorld.getState();
        if (!state.is(block)) return false;

        for (Map.Entry<String, String> entry : vagueProperties.entrySet()) {
            Property<?> property = block.getStateDefinition().getProperty(entry.getKey());
            if (property == null) return false;
            Comparable<?> expected = property.getValue(entry.getValue()).orElse(null);
            if (expected == null || !expected.equals(state.getValue(property))) return false;
        }

        if (nbt == null || nbt.isEmpty()) return true;
        BlockEntity entity = inWorld.getEntity();
        return entity != null && isNbtEqual(nbt, entity, inWorld.getLevel());
    }

    static boolean isNbtEqual(CompoundTag expected, BlockEntity actual, LevelReader level) {
        return NbtUtils.compareNbt(expected, actual.saveWithFullMetadata(level.registryAccess()), true);
    }
}
