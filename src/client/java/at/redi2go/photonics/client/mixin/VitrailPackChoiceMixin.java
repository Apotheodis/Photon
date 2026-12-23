package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.config.ShaderPackBridge;
import dev.vitrail.render.PackChoice;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every Vitrail pack load starts here, including the ones that end with no pack at all. */
@Mixin(value = PackChoice.class, remap = false)
public abstract class VitrailPackChoiceMixin {
    @Inject(method = "load", at = @At("HEAD"))
    private static void photonics$forgetPack(Path gameDirectory, CallbackInfo callback) {
        Minecraft.getInstance().execute(ShaderPackBridge::clear);
    }
}
