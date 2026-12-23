package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.config.IrisPackBlockIds;
import at.redi2go.photonics.client.config.ShaderPackBridge;
import at.redi2go.photonics.client.api.PhotonicsShaderSettings;
import com.google.common.collect.ImmutableList;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.preprocessor.PropertiesPreprocessor;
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
            ShaderPackBridge.clear();
            return;
        }

        try {
            String contents = Files.readString(propertiesPath, StandardCharsets.UTF_8);
            ShaderPack pack = (ShaderPack) (Object) this;
            var settings = PhotonicsShaderSettings.parse(
                PropertiesPreprocessor.preprocessSource(contents, pack.getShaderPackOptions(), environmentDefines),
                Photonics.LOGGER::warn
            );
            ShaderPackBridge.load("Iris", contents, settings, new IrisPackBlockIds(pack.getIdMap()));
        } catch (IOException | RuntimeException exception) {
            ShaderPackBridge.clear();
            Photonics.error("Could not load Photonics light definitions from shaders.properties.", exception);
        }
    }
}
