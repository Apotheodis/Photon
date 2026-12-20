package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.render.PhotonicsRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Binds Photonics resource lifetime and compute validation to Iris' world-pipeline stages. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisRenderingPipelineMixin {
    @Inject(method = "beginLevelRendering()V", at = @At("HEAD"), remap = false)
    private void photonics$beginPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineBegin();
    }

    @Inject(method = "renderShadows", at = @At("HEAD"), remap = false)
    private void photonics$validateComputeBeforeWorldPass(CallbackInfo ci) {
        PhotonicsRenderer.onFrameStart(((IrisRenderingPipeline) (Object) this).getPackSamplers());
    }

    @Inject(method = "beginTranslucents()V", at = @At("HEAD"), remap = false)
    private void photonics$validateComputeBeforeDeferredPass(CallbackInfo ci) {
        PhotonicsRenderer.onFrameStart(((IrisRenderingPipeline) (Object) this).getPackSamplers());
    }

    @Inject(method = "destroy()V", at = @At("HEAD"), remap = false)
    private void photonics$destroyPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineDestroy();
    }
}
