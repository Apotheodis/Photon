package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.render.PhotonicsRenderer;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs Photonics compute validation inside Iris' own composite render command context. */
@Mixin(value = CompositeRenderer.class, remap = false)
public abstract class CompositeRendererMixin {
    @Shadow @Final private IrisRenderingPipeline pipeline;

    @Inject(method = "renderAll()V", at = @At("HEAD"), remap = false)
    private void photonics$prepareComputeProbe(CallbackInfo ci) {
        PhotonicsRenderer.onFrameStart(pipeline.getPackSamplers());
    }

    @Inject(method = "renderAll()V", at = @At("RETURN"), remap = false)
    private void photonics$dispatchComputeProbe(CallbackInfo ci) {
        PhotonicsRenderer.dispatchComputeProbeIfReady();
    }
}
