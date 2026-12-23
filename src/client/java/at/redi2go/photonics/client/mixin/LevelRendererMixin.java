package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.render.PhotonicsRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The head of the level frame, where no render pass is open. Iris and Vitrail start here too. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void photonics$onLevelRender(CallbackInfo callback) {
        PhotonicsRenderer.onLevelRender();
    }
}
