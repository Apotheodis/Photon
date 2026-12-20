package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import java.util.Arrays;
import java.util.Objects;
import net.irisshaders.iris.shaderpack.loading.ProgramArrayId;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import org.joml.Vector3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds a tiny storage-image compute source to Iris' native BEGIN composite stage. */
@Mixin(value = ProgramSet.class, remap = false)
public abstract class ProgramSetMixin {
    private static final String PHOTONICS_PROBE_SOURCE = """
        #version 430
        layout(local_size_x = 1, local_size_y = 1, local_size_z = 1) in;
        layout(r32ui) writeonly uniform uimage3D photonics_probe_image;

        void main() {
            imageStore(photonics_probe_image, ivec3(0), uvec4(0x50484F54u, 0u, 0u, 0u));
        }
        """;

    @Inject(
        method = "getComposite(Lnet/irisshaders/iris/shaderpack/loading/ProgramArrayId;)[Lnet/irisshaders/iris/shaderpack/programs/ProgramSource;",
        at = @At("RETURN"),
        cancellable = true,
        remap = false
    )
    private void photonics$addBeginComputeOnlySlot(
        ProgramArrayId programArrayId,
        CallbackInfoReturnable<ProgramSource[]> cir
    ) {
        if (programArrayId == ProgramArrayId.Begin && cir.getReturnValue().length == 0) {
            cir.setReturnValue(new ProgramSource[] { null });
            Photonics.info("Added a compute-only placeholder slot to Iris' empty BEGIN program array.");
        }
    }

    @Inject(
        method = "getCompute(Lnet/irisshaders/iris/shaderpack/loading/ProgramArrayId;)[[Lnet/irisshaders/iris/shaderpack/programs/ComputeSource;",
        at = @At("RETURN"),
        cancellable = true,
        remap = false
    )
    private void photonics$addBeginComputeProbe(
        ProgramArrayId programArrayId,
        CallbackInfoReturnable<ComputeSource[][]> cir
    ) {
        if (programArrayId != ProgramArrayId.Begin) {
            return;
        }

        ProgramSet programSet = (ProgramSet) (Object) this;
        int passCount = programSet.getComposite(programArrayId).length;
        if (passCount == 0) {
            return;
        }

        ComputeSource[][] original = cir.getReturnValue();
        ComputeSource[][] updated = new ComputeSource[passCount][];
        for (int i = 0; i < passCount; i++) {
            updated[i] = i < original.length && original[i] != null
                ? original[i]
                : new ComputeSource[0];
        }

        if (Arrays.stream(updated[0]).filter(Objects::nonNull).anyMatch(source -> "photonics_compute_probe".equals(source.getName()))) {
            return;
        }

        ComputeSource probe = new ComputeSource(
            "photonics_compute_probe",
            PHOTONICS_PROBE_SOURCE,
            programSet,
            ShaderProperties.empty()
        );
        probe.setWorkGroups(new Vector3i(1, 1, 1));

        ComputeSource[] firstPass = Arrays.copyOf(updated[0], updated[0].length + 1);
        firstPass[firstPass.length - 1] = probe;
        updated[0] = firstPass;
        cir.setReturnValue(updated);
        PhotonicsRenderer.markComputeProbeInjected();
        Photonics.info("Injected Photonics BEGIN compute source into Iris ProgramSet ({} composite slots).", passCount);
    }
}
