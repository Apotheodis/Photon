package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import java.util.Set;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.targets.CustomImage;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.gl.texture.PixelFormat;
import net.irisshaders.iris.gl.texture.PixelType;
import net.irisshaders.iris.gl.texture.TextureType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Binds Photonics resources and its custom image to Iris' world-pipeline lifecycle. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisRenderingPipelineMixin {
    @ModifyArg(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/pipeline/CompositeRenderer;<init>(Lnet/irisshaders/iris/pipeline/IrisRenderingPipeline;Lnet/irisshaders/iris/pipeline/CompositePass;Lnet/irisshaders/iris/shaderpack/properties/PackDirectives;[Lnet/irisshaders/iris/shaderpack/programs/ProgramSource;[[Lnet/irisshaders/iris/shaderpack/programs/ComputeSource;Lnet/irisshaders/iris/targets/RenderTargets;Lnet/irisshaders/iris/gl/buffer/ShaderStorageBufferHolder;Lnet/irisshaders/iris/gl/texture/TextureAccess;Lnet/irisshaders/iris/uniforms/FrameUpdateNotifier;Lnet/irisshaders/iris/pathways/CenterDepthSampler;Lnet/irisshaders/iris/targets/BufferFlipper;Ljava/util/function/Supplier;Lnet/irisshaders/iris/shaderpack/texture/TextureStage;Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;Ljava/util/Set;Lit/unimi/dsi/fastutil/ints/Int2BooleanMap;Lnet/irisshaders/iris/uniforms/custom/CustomUniforms;)V",
            ordinal = 0
        ),
        index = 15,
        remap = false
    )
    private Set<CustomImage> photonics$registerComputeProbeImage(Set<CustomImage> customImages) {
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
        Photonics.info("Registered Photonics 3D R32UI custom image on Iris BEGIN composite renderer.");
        return customImages;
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
