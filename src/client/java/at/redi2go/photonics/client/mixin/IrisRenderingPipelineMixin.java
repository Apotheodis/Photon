package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.render.PhotonicsRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Injects Photonics' native compute-only BEGIN pass and binds renderer lifecycle to Iris. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisRenderingPipelineMixin {
    @Inject(method = "beginLevelRendering()V", at = @At("HEAD"), remap = false)
    private void photonics$beginPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineBegin();
    }

    @Inject(
        method = "finalizeLevelRendering()V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/pipeline/CompositeRenderer;renderAll()V",
            ordinal = 0,
            shift = At.Shift.AFTER
        ),
        remap = false
    )
    private void photonics$verifyBeginComputeDispatch(CallbackInfo ci) {
        PhotonicsRenderer.onBeginCompositePassComplete();
    }

    @Inject(method = "destroy()V", at = @At("HEAD"), remap = false)
    private void photonics$destroyPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineDestroy();
    }
}
