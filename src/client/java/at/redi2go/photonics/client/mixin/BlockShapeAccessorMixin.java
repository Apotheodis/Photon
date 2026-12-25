package at.redi2go.photonics.client.mixin;

import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the protected collision-shape lookup so geometry can be voxelised outside the block. */
@Mixin(BlockBehaviour.class)
public interface BlockShapeAccessorMixin {
    @Accessor("getCollisionShape")
    VoxelShape photonics$collisionShape(BlockState state, BlockGetter level, net.minecraft.core.BlockPos pos, CollisionContext context);
}
