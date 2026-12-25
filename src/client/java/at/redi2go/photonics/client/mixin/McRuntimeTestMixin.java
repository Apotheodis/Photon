package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.test.PhotonicsClientRuntimeTest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * CI only: holds mc-runtime-test through its documented {@code tickHook()} until
 * the runtime probe has a verdict. Does nothing unless the probe is enabled.
 */
@Pseudo
@Mixin(targets = "me.earth.mc_runtime_test.McRuntimeTest", remap = false)
public abstract class McRuntimeTestMixin {
    @Inject(method = "tickHook", at = @At("HEAD"), cancellable = true, remap = false)
    private static void photonics$holdForProbe(CallbackInfoReturnable<Boolean> cir) {
        if (PhotonicsClientRuntimeTest.holdsHarness()) {
            cir.setReturnValue(false);
        }
    }
}
