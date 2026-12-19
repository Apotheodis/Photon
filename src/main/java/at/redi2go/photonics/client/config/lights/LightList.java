package at.redi2go.photonics.client.config.lights;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import java.util.Comparator;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class LightList {
    private final ListMultimap<Block, BlockLightInfo> lights = ArrayListMultimap.create();

    public Set<Block> keySet() {
        return lights.keySet();
    }

    public void clear() {
        lights.clear();
    }

    public void add(BlockLightInfo light) {
        lights.put(light.block(), light);
    }

    public void sort() {
        for (Block block : lights.keySet()) {
            lights.get(block).sort(Comparator.reverseOrder());
        }
    }

    public BlockLightInfo get(BlockPos position, LevelReader level) {
        for (BlockLightInfo light : lights.get(level.getBlockState(position).getBlock())) {
            if (light.intensity() == 0.0F) return null;
            if (light.emitsLight(position, level)) return light;
        }
        return null;
    }

    /**
     * Evaluates a supplied state using a synthetic view over the caller's level.
     * This preserves state-property and block-entity predicate semantics without
     * requiring the queried state to exist in the live world.
     */
    public BlockLightInfo get(BlockState state, LevelReader context) {
        return get(BlockPos.ZERO, new BlockStateLevelReader(context, state));
    }

    public BlockLightInfo getDefault(Block block, LevelReader context) {
        return get(block.defaultBlockState(), context);
    }

    public boolean isTraced(Block block) {
        for (BlockLightInfo light : lights.get(block)) {
            if (light.requestedTrace()) return true;
        }
        return false;
    }

    @Override
    public int hashCode() {
        return lights.hashCode();
    }

    @Override
    public boolean equals(Object other) {
        return other == this || other instanceof LightList list && list.lights.equals(lights);
    }
}
