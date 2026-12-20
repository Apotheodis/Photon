package at.redi2go.photonics.client.mixin;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import java.lang.reflect.Field;
import java.util.EnumMap;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.loading.ProgramArrayId;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import org.joml.Vector3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Injects Photonics' native compute-only BEGIN pass and binds renderer lifecycle to Iris. */
@Mixin(value = IrisRenderingPipeline.class, remap = false)
public abstract class IrisRenderingPipelineMixin {
    private static final String PHOTONICS_PROBE_SOURCE = """
        #version 430
        layout(local_size_x = 1, local_size_y = 1, local_size_z = 1) in;

        void main() {
        }
        """;

    @Inject(
        method = "<init>(Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;)V",
        at = @At(
            value = "INVOKE",
            target = "Ljava/lang/Object;<init>()V",
            shift = At.Shift.AFTER
        ),
        remap = false
    )
    private void photonics$injectNativeComputeProbe(ProgramSet programSet, CallbackInfo ci) {
        try {
            Field compositeField = ProgramSet.class.getDeclaredField("compositePrograms");
            Field computeField = ProgramSet.class.getDeclaredField("computePrograms");
            compositeField.setAccessible(true);
            computeField.setAccessible(true);

            @SuppressWarnings("unchecked")
            EnumMap<ProgramArrayId, ProgramSource[]> composites =
                (EnumMap<ProgramArrayId, ProgramSource[]>) compositeField.get(programSet);
            @SuppressWarnings("unchecked")
            EnumMap<ProgramArrayId, ComputeSource[][]> computePrograms =
                (EnumMap<ProgramArrayId, ComputeSource[][]>) computeField.get(programSet);

            ProgramSource[] beginPrograms = composites.get(ProgramArrayId.Begin);
            if (beginPrograms == null || beginPrograms.length == 0) {
                beginPrograms = new ProgramSource[] { null };
                composites.put(ProgramArrayId.Begin, beginPrograms);
            }

            ComputeSource[][] existing = computePrograms.get(ProgramArrayId.Begin);
            ComputeSource[][] updated = new ComputeSource[beginPrograms.length][];
            for (int i = 0; i < updated.length; i++) {
                updated[i] = existing != null && i < existing.length && existing[i] != null
                    ? existing[i]
                    : new ComputeSource[0];
            }

            ComputeSource probe = new ComputeSource(
                "photonics_compute_probe",
                PHOTONICS_PROBE_SOURCE,
                programSet,
                ShaderProperties.empty()
            );
            probe.setWorkGroups(new Vector3i(1, 1, 1));

            ComputeSource[] firstPass = updated[0];
            ComputeSource[] extended = java.util.Arrays.copyOf(firstPass, firstPass.length + 1);
            extended[extended.length - 1] = probe;
            updated[0] = extended;
            computePrograms.put(ProgramArrayId.Begin, updated);

            PhotonicsRenderer.markComputeProbeInjected();
            Photonics.info(
                "Injected native Photonics compute-only BEGIN pass into Iris ProgramSet ({} slots).",
                updated.length
            );
        } catch (ReflectiveOperationException | RuntimeException failure) {
            throw new IllegalStateException("Failed to inject Photonics native compute probe into Iris ProgramSet", failure);
        }
    }

    @Inject(method = "beginLevelRendering()V", at = @At("HEAD"), remap = false)
    private void photonics$beginPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineBegin();
    }

    @Inject(
        method = "beginLevelRendering()V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/irisshaders/iris/pipeline/CompositeRenderer;renderAll()V",
            ordinal = 0,
            shift = At.Shift.AFTER
        ),
        remap = false
    )
    private void photonics$verifyBeginComputeDispatch(CallbackInfo ci) {
        PhotonicsRenderer.onBeginCompositePassComplete();
    }

    @Inject(method = "destroy()V", at = @At("HEAD"), remap = false)
    private void photonics$destroyPipeline(CallbackInfo ci) {
        PhotonicsRenderer.onPipelineDestroy();
    }
}
