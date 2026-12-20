package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import java.util.Set;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.targets.CustomImage;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.gl.texture.PixelFormat;
import net.irisshaders.iris.gl.texture.PixelType;
import net.irisshaders.iris.gl.texture.TextureType;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Binds Photonics resources and its custom image to Iris' world-pipeline lifecycle. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisRenderingPipelineMixin {
    @Shadow @Final private Set<CustomImage> customImages;

    @Inject(
        method = "<init>",
        at = @At(
            value = "FIELD",
            target = "Lnet/irisshaders/iris/pipeline/IrisRenderingPipeline;customImages:Ljava/util/Set;",
            opcode = Opcodes.PUTFIELD,
            shift = At.Shift.AFTER
        ),
        remap = false
    )
    private void photonics$registerComputeProbeImage(CallbackInfo ci) {
        customImages.add(new CustomImage(
            "photonics_probe_image",
            "photonics_probe_image",
            TextureType.TEXTURE_3D,
            PixelFormat.RED_INTEGER,
            InternalTextureFormat.R32UI,
            PixelType.UNSIGNED_INT,
            false,
            1,
            1,
            1
        ));
        Photonics.info("Registered Photonics 3D R32UI custom image before Iris composite renderer construction.");
    }

    @Inject(method = "beginLevelRendering()V", at = @At("HEAD"), remap = false)
    private void photonics$beginPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineBegin();
    }

    @Inject(method = "destroy()V", at = @At("HEAD"), remap = false)
    private void photonics$destroyPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineDestroy();
    }
}
