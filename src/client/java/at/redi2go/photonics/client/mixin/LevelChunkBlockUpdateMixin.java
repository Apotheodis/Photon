package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.PhotonicsClientDiagnostics;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import at.redi2go.photonics.client.rendering.world.WorldRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the sparse Photonics section table synchronized with live client block changes. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkBlockUpdateMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void photonics$afterSetBlockState(
        BlockPos position,
        BlockState newState,
        int flags,
        CallbackInfoReturnable<BlockState> callback
    ) {
        if (callback.getReturnValue() == null) return;

        Level level = ((LevelChunk) (Object) this).getLevel();
        if (!(level instanceof ClientLevel)) return;

        PhotonicsClientDiagnostics.recordBlockUpdateMixinCall();
        WorldRegistry registry = PhotonicsRenderer.worldRegistry();
        if (registry != null) registry.onBlockUpdate(level, position, newState);
    }
}
