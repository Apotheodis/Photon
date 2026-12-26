package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.rendering.world.LightRegistry;
import at.redi2go.photonics.client.rendering.world.WorldRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * The first lighting pass that consumes the voxel grid and the traced-light
 * buffer together. One compute invocation per section marches a ray from the
 * section center toward each light and writes the unshadowed contribution to
 * a per-section buffer. It does not yet composite onto the framebuffer; that
 * needs a graphics pipeline and a depth sampler, which is the next stage.
 *
 * <p>The pass is gated on a fully uploaded voxel world and a non-empty light
 * list, and it fails closed: a dispatch error disables it for the generation
 * instead of crashing the client.
 */
public final class VulkanTracedLightPass implements AutoCloseable {
    private static final String SHADER = "/assets/photonics/shaders/compute/traced_light.comp";
    private static final int SECTION_GRID_CELLS = 64 * 64 * 64;
    private static final int SECTION_LIGHT_BYTES = SECTION_GRID_CELLS * 4 * Float.BYTES;

    private VulkanComputePipeline pipeline;
    private VulkanStorageBuffer sectionLight;
    private boolean closed;
    private boolean failed;
    private int dispatches;

    /** Call outside any render pass, after the voxel self-test has passed. */
    public void dispatch(WorldRegistry world, LightRegistry lights) {
        if (closed || failed || VulkanContext.isInRenderPass()) return;
        if (world.uploadedSections() == null) return;
        if (lights == null || lights.lightCount() == 0) return;

        try {
            if (pipeline == null) {
                pipeline = new VulkanComputePipeline("traced_light.comp", source(), 4);
                sectionLight = VulkanStorageBuffer.create("photonics:section_light", SECTION_LIGHT_BYTES);
            }
            pipeline.dispatch(
                SECTION_GRID_CELLS / 64 + 1, 1, 1,
                (VulkanGpuBuffer) world.chunkMemoryManager().buffer(),
                (VulkanGpuBuffer) world.sectionGridManager().buffer(),
                (VulkanGpuBuffer) lights.lightsBuffer(),
                sectionLight
            );
            dispatches++;
        } catch (RuntimeException failure) {
            failed = true;
            Photonics.error("Photonics traced-light pass failed; disabling it for this world", failure);
            close();
        }
    }

    /** How many times the pass has dispatched in this generation. */
    public int dispatches() {
        return dispatches;
    }

    public boolean failed() {
        return failed;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (pipeline != null) pipeline.close();
        if (sectionLight != null) sectionLight.close();
        pipeline = null;
        sectionLight = null;
    }

    private static String source() {
        try (InputStream stream = VulkanTracedLightPass.class.getResourceAsStream(SHADER)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + SHADER);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
