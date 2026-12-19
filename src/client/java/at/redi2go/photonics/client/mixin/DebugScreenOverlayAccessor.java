package at.redi2go.photonics.client.mixin;

import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.util.debugchart.LocalSampleLogger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Accesses the vanilla frame-time samples for Photonics' debug entry. */
@Mixin(DebugScreenOverlay.class)
public interface DebugScreenOverlayAccessor {
    @Accessor("frameTimeLogger")
    LocalSampleLogger photonics$getFrameTimeLogger();
}
