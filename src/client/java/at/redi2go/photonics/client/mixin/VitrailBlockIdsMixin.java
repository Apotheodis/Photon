package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.api.PhotonicsShaderSettings;
import at.redi2go.photonics.client.config.ShaderPackBridge;
import at.redi2go.photonics.client.config.VitrailPackBlockIds;
import dev.vitrail.pack.id.BlockIds;
import dev.vitrail.pack.source.PropertiesFile;
import dev.vitrail.pack.source.ShaderPackSource;
import java.io.IOException;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vitrail reads block.properties once per pack load, with the pack open and its
 * option values resolved. That is everything Photonics needs from a pack.
 */
@Mixin(value = BlockIds.class, remap = false)
public abstract class VitrailBlockIdsMixin {
    @Inject(method = "read", at = @At("RETURN"))
    private static void photonics$loadPack(
        ShaderPackSource source,
        Map<String, String> defines,
        CallbackInfoReturnable<BlockIds> callback
    ) {
        VitrailPackBlockIds ids = new VitrailPackBlockIds(callback.getReturnValue());
        try {
            var file = source.file("shaders.properties");
            if (file.isEmpty()) return;
            String contents = String.join("\n", source.readLines(file.get()));
            StringBuilder active = new StringBuilder();
            PropertiesFile.read(source, "shaders.properties")
                .walk(defines, line -> active.append(line).append('\n'));
            var settings = PhotonicsShaderSettings.parse(active.toString(), Photonics.LOGGER::warn);
            Minecraft.getInstance().execute(() -> ShaderPackBridge.load("Vitrail", contents, settings, ids));
        } catch (IOException | RuntimeException exception) {
            Photonics.error("Could not read Photonics settings from the Vitrail shader pack.", exception);
        }
    }
}
