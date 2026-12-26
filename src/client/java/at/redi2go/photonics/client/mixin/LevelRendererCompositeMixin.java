package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.render.PhotonicsRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The tail of the level frame, after the world has been drawn into the main
 * render target. The composite reads that target's depth texture and blends
 * the traced light on top. The head hook in {@link LevelRendererMixin} runs the
 * compute pass before any render pass is open.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererCompositeMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void photonics$onLevelRenderTail(CallbackInfo callback) {
        PhotonicsRenderer.onLevelRenderComposite();
    }
}
