package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.render.PhotonicsRenderer;
import net.irisshaders.iris.pipeline.VanillaRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps Photonics' renderer lifecycle active when Iris uses its vanilla
 * pipeline (no shaderpack selected). IrisRenderingPipelineMixin handles
 * shaderpack-backed pipelines.
 */
@Mixin(VanillaRenderingPipeline.class)
public abstract class VanillaRenderingPipelineMixin {
    @Inject(method = "beginLevelRendering", at = @At("HEAD"))
    private void photonics$onBeginLevelRendering(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineBegin();
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void photonics$onDestroy(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineDestroy();
    }
}
