package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import java.util.Arrays;
import java.util.EnumMap;
import net.irisshaders.iris.shaderpack.loading.ProgramArrayId;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import org.joml.Vector3i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a Photonics compute-only BEGIN source after Iris has fully populated ProgramSet,
 * but before IrisRenderingPipeline consumes the program arrays.
 */
@Mixin(value = ProgramSet.class, remap = false)
public abstract class ProgramSetMixin {
    private static final String PHOTONICS_PROBE_SOURCE = """
        #version 430
        layout(local_size_x = 1, local_size_y = 1, local_size_z = 1) in;

        void main() {
        }
        """;

    @Shadow @Final
    private EnumMap<ProgramArrayId, ProgramSource[]> compositePrograms;

    @Shadow @Final
    private EnumMap<ProgramArrayId, ComputeSource[][]> computePrograms;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void photonics$injectNativeComputeProbe(CallbackInfo ci) {
        ProgramArrayId stage = ProgramArrayId.Begin;
        ProgramSource[] beginPrograms = compositePrograms.get(stage);
        if (beginPrograms == null || beginPrograms.length == 0) {
            beginPrograms = new ProgramSource[] { null };
            compositePrograms.put(stage, beginPrograms);
        }

        ComputeSource[][] existing = computePrograms.get(stage);
        ComputeSource[][] updated = new ComputeSource[beginPrograms.length][];
        for (int i = 0; i < updated.length; i++) {
            updated[i] = existing != null && i < existing.length && existing[i] != null
                ? existing[i]
                : new ComputeSource[0];
        }

        ComputeSource probe = new ComputeSource(
            "photonics_compute_probe",
            PHOTONICS_PROBE_SOURCE,
            (ProgramSet) (Object) this,
            ShaderProperties.empty()
        );
        probe.setWorkGroups(new Vector3i(1, 1, 1));

        ComputeSource[] firstPass = updated[0];
        ComputeSource[] extended = Arrays.copyOf(firstPass, firstPass.length + 1);
        extended[extended.length - 1] = probe;
        updated[0] = extended;
        computePrograms.put(stage, updated);

        PhotonicsRenderer.markComputeProbeInjected();
        Photonics.info(
            "Injected native Photonics compute-only BEGIN pass into Iris ProgramSet before pipeline construction ({} slots).",
            updated.length
        );
    }
}
