package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.config.PhotonicsConfig;
import at.redi2go.photonics.client.config.ShaderPackLights;
import com.google.common.collect.ImmutableList;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.ShaderPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShaderPack.class, remap = false)
public abstract class ShaderPackMixin {
    @Inject(
        method = "<init>(Ljava/nio/file/Path;Ljava/util/Map;Lcom/google/common/collect/ImmutableList;Z)V",
        at = @At("TAIL"),
        remap = false
    )
    private void photonics$loadShaderPackLights(
        Path root,
        Map<String, String> changedConfigs,
        ImmutableList<StringPair> environmentDefines,
        boolean isZip,
        CallbackInfo ci
    ) {
        Path propertiesPath = root.resolve("shaders.properties");
        if (!Files.isRegularFile(propertiesPath)) {
            PhotonicsConfig.setShaderPackProvider(null);
            return;
        }

        try {
            String contents = Files.readString(propertiesPath, StandardCharsets.UTF_8);
            ShaderPackLights provider = ShaderPackLights.parse(contents, (ShaderPack) (Object) this);
            PhotonicsConfig.setShaderPackProvider(provider);
            Photonics.info("Loaded Photonics light definitions from the active Iris shader pack.");
        } catch (IOException | RuntimeException exception) {
            PhotonicsConfig.setShaderPackProvider(null);
            Photonics.error("Could not load Photonics light definitions from shaders.properties.", exception);
        }
    }
}
