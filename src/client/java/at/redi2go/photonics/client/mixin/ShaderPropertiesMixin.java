package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.api.AlphaMode;
import at.redi2go.photonics.client.api.LightingMode;
import at.redi2go.photonics.client.api.PhotonicsProperties;
import at.redi2go.photonics.client.api.PhotonicsShaderSettings;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.helpers.OptionalBoolean;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.preprocessor.PropertiesPreprocessor;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShaderProperties.class, remap = false)
public abstract class ShaderPropertiesMixin implements PhotonicsProperties {
    @Unique
    private PhotonicsShaderSettings photonics$settings = PhotonicsShaderSettings.defaults();

    @Inject(method = "<init>()V", at = @At("TAIL"), remap = false)
    private void photonics$initializeEmpty(CallbackInfo ci) {
        photonics$settings = PhotonicsShaderSettings.defaults();
    }

    @Inject(
        method = "<init>(Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/option/ShaderPackOptions;Ljava/lang/Iterable;)V",
        at = @At("TAIL")
    )
    private void photonics$parseShaderProperties(
        String contents,
        ShaderPackOptions options,
        Iterable<StringPair> environmentDefines,
        CallbackInfo ci
    ) {
        try {
            String preprocessed = PropertiesPreprocessor.preprocessSource(contents, options, environmentDefines);
            photonics$settings = PhotonicsShaderSettings.parse(preprocessed, Iris.logger::warn);
        } catch (RuntimeException exception) {
            Iris.logger.error("Could not parse Photonics shader-pack directives; using defaults.", exception);
            photonics$settings = PhotonicsShaderSettings.defaults();
        }
    }

    @Unique
    private OptionalBoolean photonics$optional(Boolean value) {
        if (value == null) return OptionalBoolean.DEFAULT;
        return value ? OptionalBoolean.TRUE : OptionalBoolean.FALSE;
    }

    @Override public OptionalBoolean isPhotonicsEnabled() { return photonics$optional(photonics$settings.photonicsEnabled()); }
    @Override public float getRenderScale() { return photonics$settings.renderScale(); }
    @Override public int getMaxLights() { return photonics$settings.maxLights(); }
    @Override public AlphaMode getAlphaMode() { return photonics$settings.alphaMode(); }
    @Override public float getEnchantmentGlintStrength() { return photonics$settings.enchantmentGlintStrength(); }
    @Override public OptionalBoolean useSeparateHandheldRays() { return photonics$optional(photonics$settings.separateHandheldRays()); }
    @Override public OptionalBoolean isGiEnabled() { return photonics$optional(photonics$settings.giEnabled()); }
    @Override public OptionalBoolean isBlockLightEnabled() { return photonics$optional(photonics$settings.blockLightEnabled()); }
    @Override public OptionalBoolean isHandheldLightEnabled() { return photonics$optional(photonics$settings.handheldLightEnabled()); }
    @Override public OptionalBoolean isLightBinningEnabled() { return photonics$optional(photonics$settings.lightBinningEnabled()); }
    @Override public OptionalBoolean voxelizeLava() { return photonics$optional(photonics$settings.voxelizeLava()); }
    @Override public LightingMode getLightingMode() { return photonics$settings.lightingMode(); }
    @Override public int getRestirInitialSamples() { return photonics$settings.restirInitialSamples(); }
    @Override public int getRestirSpatialReuseSamples() { return photonics$settings.restirSpatialReuseSamples(); }
    @Override public float getRestirSpatialReuseRadius() { return photonics$settings.restirSpatialReuseRadius(); }
    @Override public int getRestirAccumulationFrames() { return photonics$settings.restirAccumulationFrames(); }
    @Override public OptionalBoolean useRestirSoftShadows() { return photonics$optional(photonics$settings.restirSoftShadows()); }
    @Override public OptionalBoolean useRestirCombinedGi() { return photonics$optional(photonics$settings.restirCombinedGi()); }
    @Override public int getRestirDenoiserPasses() { return photonics$settings.restirDenoiserPasses(); }
    @Override public int getMaxSamples() { return photonics$settings.maxSamples(); }
}
