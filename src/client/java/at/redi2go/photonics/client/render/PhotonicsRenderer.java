package at.redi2go.photonics.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import at.redi2go.photonics.client.Photonics;
import net.irisshaders.iris.Iris;

/**
 * Attaches the lifecycle controller to Iris world-pipeline creation and
 * destruction. This currently validates capabilities only; no render passes
 * or Photonics compute programs are registered yet.
 */
public final class PhotonicsRenderer {
    private static final RendererLifecycle LIFECYCLE =
        new RendererLifecycle(RenderSystem::isOnRenderThread);

    private static boolean pipelineAttempted;

    private PhotonicsRenderer() {
    }

    public static void onPipelineBegin() {
        LIFECYCLE.assertRenderThreadAccess();
        if (pipelineAttempted || LIFECYCLE.state() != RendererLifecycle.State.INACTIVE) {
            return;
        }
        pipelineAttempted = true;

        try {
            RendererLifecycle.Capabilities capabilities = IrisBackendCapabilities.probe(LIFECYCLE);
            long generation = LIFECYCLE.begin(capabilities);
            LIFECYCLE.activate();
            Photonics.info(
                "Iris {} backend passed Photonics GPU capability checks; renderer lifecycle generation {} is armed. "
                    + "No Photonics render passes are active yet.",
                capabilities.backend(),
                generation
            );
        } catch (RuntimeException | Error failure) {
            Photonics.warn(
                "Photonics rendering remains disabled for this Iris pipeline: {}",
                failure.getMessage()
            );
        }
    }

    public static void onPipelineDestroy() {
        LIFECYCLE.assertRenderThreadAccess();
        pipelineAttempted = false;
        if (LIFECYCLE.state() == RendererLifecycle.State.INACTIVE) {
            return;
        }

        try {
            LIFECYCLE.close();
        } catch (RuntimeException failure) {
            Photonics.error("Could not fully dispose the Photonics renderer lifecycle", failure);
        }
    }

    public static void onClientStopping() {
        onPipelineDestroy();
    }
}
