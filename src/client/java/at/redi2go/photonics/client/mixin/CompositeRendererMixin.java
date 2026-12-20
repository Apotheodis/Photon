package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.render.PhotonicsRenderer;
import net.irisshaders.iris.pipeline.CompositePass;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Confirms Iris completed the BEGIN composite pass containing Photonics' native compute source. */
@Mixin(value = CompositeRenderer.class, remap = false)
public abstract class CompositeRendererMixin {
    @Shadow @Final private CompositePass compositePass;

    @Inject(method = "renderAll()V", at = @At("HEAD"), remap = false)
    private void photonics$beginProbePass(CallbackInfo ci) {
        PhotonicsRenderer.onCompositePassBegin(compositePass == CompositePass.BEGIN);
    }

    @Inject(method = "renderAll()V", at = @At("RETURN"), remap = false)
    private void photonics$completeProbePass(CallbackInfo ci) {
        PhotonicsRenderer.onCompositePassComplete(compositePass == CompositePass.BEGIN);
    }
}
