package at.redi2go.photonics.client.config.lights;

import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A lightweight LevelReader view that presents one supplied block state at
 * every queried position while delegating world services to a real level.
 * Used only for evaluating default-state predicates (e.g. handheld lights).
 */
final class BlockStateLevelReader implements LevelReader {
    private final LevelReader delegate;
    private final BlockState state;

    BlockStateLevelReader(LevelReader delegate, BlockState state) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.state = Objects.requireNonNull(state, "state");
    }

    @Override public boolean hasChunk(int x, int z) { return delegate.hasChunk(x, z); }
    @Override public BlockState getBlockState(BlockPos pos) { return state; }
    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public RegistryAccess registryAccess() { return delegate.registryAccess(); }
    @Override public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean create) {
        return delegate.getChunk(x, z, status, create);
    }
    @Override public int getHeight(Heightmap.Types type, int x, int z) {
        return delegate.getHeight(type, x, z);
    }
    @Override public int getSkyDarken() { return delegate.getSkyDarken(); }
    @Override public BiomeManager getBiomeManager() { return delegate.getBiomeManager(); }
    @Override public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return delegate.getUncachedNoiseBiome(x, y, z);
    }
    @Override public boolean isClientSide() { return delegate.isClientSide(); }
    @Override public int getSeaLevel() { return delegate.getSeaLevel(); }
    @Override public DimensionType dimensionType() { return delegate.dimensionType(); }
    @Override public FeatureFlagSet enabledFeatures() { return delegate.enabledFeatures(); }
    @Override public EnvironmentAttributeReader environmentAttributes() {
        return delegate.environmentAttributes();
    }
    @Override public float getShade(Direction direction, boolean shade) {
        return delegate.getShade(direction, shade);
    }
    @Override public LevelLightEngine getLightEngine() { return delegate.getLightEngine(); }
    @Override public WorldBorder getWorldBorder() { return delegate.getWorldBorder(); }
    @Override public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
        return delegate.getEntityCollisions(entity, box);
    }
    @Override public FluidState getFluidState(BlockPos pos) { return delegate.getFluidState(pos); }
}
