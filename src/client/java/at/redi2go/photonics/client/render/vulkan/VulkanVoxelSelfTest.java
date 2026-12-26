package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.VoxelChecksum;
import at.redi2go.photonics.client.rendering.world.PChunk;
import at.redi2go.photonics.client.rendering.world.WorldRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.lwjgl.system.MemoryUtil;

/**
 * Proves the voxel path end to end once per renderer generation: a compute
 * shader reads the uploaded sections and its checksum must equal the CPU's.
 */
public final class VulkanVoxelSelfTest implements AutoCloseable {
    public enum Status { WAITING, DISPATCHED, PASSED, FAILED }

    private static final String SHADER = "/assets/photonics/shaders/compute/voxel_checksum.comp";
    private static final String GRID_PROBE_SHADER = "/assets/photonics/shaders/compute/section_grid_probe.comp";
    private static final String SHADOW_PROBE_SHADER = "/assets/photonics/shaders/compute/shadow_probe.comp";
    private static final String TRACED_LIGHT_SHADER = "/assets/photonics/shaders/compute/traced_light.comp";
    private static final int RESULT_BYTES = 2 * Integer.BYTES;

    private Status status = Status.WAITING;
    private String detail = "no fully uploaded voxel sections yet";
    private boolean closed;

    /** Call outside any render pass. Does nothing until all queued sections are uploaded. */
    public void dispatchWhenReady(WorldRegistry world) {
        if (closed || status != Status.WAITING || VulkanContext.isInRenderPass()) return;
        WorldRegistry.UploadedSections sections = world.uploadedSections();
        if (sections == null) return;

        status = Status.DISPATCHED;
        int count = sections.wordOffsets().length;
        detail = count + " sections dispatched";
        GpuBuffer readback = RenderSystem.getDevice().createBuffer(
            () -> "photonics:self_test_readback",
            GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
            RESULT_BYTES
        );
        GpuBuffer checksumReadback = RenderSystem.getDevice().createBuffer(
            () -> "photonics:self_test_checksum_readback",
            GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
            RESULT_BYTES
        );
        GpuBuffer gridReadback = RenderSystem.getDevice().createBuffer(
            () -> "photonics:self_test_grid_readback",
            GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
            RESULT_BYTES
        );
        GpuBuffer shadowReadback = RenderSystem.getDevice().createBuffer(
            () -> "photonics:self_test_shadow_readback",
            GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
            RESULT_BYTES
        );
        GpuBuffer tracedReadback = RenderSystem.getDevice().createBuffer(
            () -> "photonics:self_test_traced_readback",
            GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
            SECTION_GRID_CELLS * 16
        );
        GpuBuffer syntheticReadback = RenderSystem.getDevice().createBuffer(
            () -> "photonics:self_test_synthetic_readback",
            GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST,
            SECTION_GRID_CELLS * 16
        );
        try (
            VulkanStorageBuffer live = VulkanStorageBuffer.create(
                "photonics:self_test_sections", (long) count * Integer.BYTES
            );
            VulkanStorageBuffer result = VulkanStorageBuffer.create("photonics:self_test_result", RESULT_BYTES);
            VulkanComputePipeline pipeline = new VulkanComputePipeline("voxel_checksum.comp", source(), 3)
        ) {
            // Closing these only queues them: they outlive the submission recorded here.
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            var offsets = MemoryUtil.memAlloc(count * Integer.BYTES);
            try {
                offsets.asIntBuffer().put(sections.wordOffsets());
                encoder.writeToBuffer(live.slice(), offsets);
            } finally {
                MemoryUtil.memFree(offsets);
            }
            pipeline.dispatch(count, 1, 1, (VulkanGpuBuffer) world.chunkMemoryManager().buffer(), live, result);
            encoder.copyToBuffer(result.slice(), checksumReadback.slice());
            int checksumOccupied;
            try (var view = readback.map(true, false)) {
                checksumOccupied = view.data().order(ByteOrder.nativeOrder()).getInt(0);
            }

            // Second pass: re-sum the chunk table through the section grid. The
            // occupied count must match the direct checksum; a wrong grid shows up
            // as a mismatch instead of a silently wrong shadow.
            try (VulkanStorageBuffer grid = VulkanStorageBuffer.create(
                "photonics:self_test_grid", (long) SECTION_GRID_CELLS * Integer.BYTES
            );
                 VulkanStorageBuffer probeResult = VulkanStorageBuffer.create(
                     "photonics:self_test_grid_result", 2 * Integer.BYTES
                 );
                 VulkanStorageBuffer lights = VulkanStorageBuffer.create(
                     "photonics:self_test_lights", 20 * Float.BYTES
                 );
                 VulkanStorageBuffer shadowResult = VulkanStorageBuffer.create(
                     "photonics:self_test_shadow_result", 2 * Integer.BYTES
                 );
                 VulkanComputePipeline gridPipeline = new VulkanComputePipeline(
                     "section_grid_probe.comp", gridProbeSource(), SECTION_GRID_CELLS / 64 + 1
                 );
                 VulkanComputePipeline shadowPipeline = new VulkanComputePipeline(
                     "shadow_probe.comp", shadowProbeSource(), 32 / 64 + 1
                 )) {
                var gridBytes = MemoryUtil.memAlloc(SECTION_GRID_CELLS * Integer.BYTES);
                try {
                    gridBytes.asIntBuffer().put(world.sectionGrid().grid());
                    encoder.writeToBuffer(grid.slice(), gridBytes);
                } finally {
                    MemoryUtil.memFree(gridBytes);
                }

                var zeros = MemoryUtil.memAlloc(2 * Integer.BYTES);
                try {
                    zeros.asIntBuffer().put(0, 0);
                    zeros.asIntBuffer().put(1, 0);
                    encoder.writeToBuffer(probeResult.slice(), zeros);
                    encoder.writeToBuffer(shadowResult.slice(), zeros);
                } finally {
                    MemoryUtil.memFree(zeros);
                }

                var lightBytes = MemoryUtil.memAlloc(20 * Float.BYTES);
                try {
                    lightBytes.asFloatBuffer().put(new float[] {
                        1.0F, 1.0F, 1.0F, 32.0F,
                        -1.0F, 1.0F, 1.0F, 32.0F,
                        0.0F, 2.0F, 0.0F, 32.0F,
                        0.0F, 0.0F, 0.0F, 1.0F,
                        0.5F, 0.5F, 0.5F, 1.0F,
                        -0.5F, 0.5F, 0.5F, 1.0F,
                        0.5F, -0.5F, 0.5F, 1.0F,
                        -0.5F, -0.5F, 0.5F, 1.0F,
                        0.0F, 0.0F, 1.0F, 1.0F,
                        0.0F, 0.0F, -1.0F, 1.0F,
                        1.0F, 0.0F, 0.0F, 1.0F,
                        -1.0F, 0.0F, 0.0F, 1.0F,
                        0.0F, 1.0F, 0.0F, 1.0F,
                        0.0F, -1.0F, 0.0F, 1.0F,
                        1.0F, 1.0F, 0.0F, 1.0F,
                        -1.0F, -1.0F, 0.0F, 1.0F,
                        0.0F, 0.0F, 0.0F, 1.0F,
                        1.0F, 0.0F, 0.0F, 1.0F,
                        0.0F, 1.0F, 0.0F, 1.0F,
                        0.0F, 0.0F, 1.0F, 1.0F
                    });
                    encoder.writeToBuffer(lights.slice(), lightBytes);
                } finally {
                    MemoryUtil.memFree(lightBytes);
                }

                gridPipeline.dispatch(
                    SECTION_GRID_CELLS / 64 + 1, 1, 1,
                    (VulkanGpuBuffer) world.chunkMemoryManager().buffer(),
                    grid, probeResult
                );
                encoder.copyToBuffer(probeResult.slice(), gridReadback.slice());

                shadowPipeline.dispatch(
                    32 / 64 + 1, 4, 1,
                    (VulkanGpuBuffer) world.chunkMemoryManager().buffer(),
                    grid, lights, shadowResult
                );
                encoder.copyToBuffer(shadowResult.slice(), shadowReadback.slice());

                // Synthetic A/B for the occlusion math: chunk 0 is open, chunk 1 has a wall
                // on its inner face, and one light sits to the left of both. The
                // traced pass must light chunk 0 and leave chunk 1 dark. This is
                // what would catch a block/chunk mapping regression.
                // Slot 0 is a dummy so the "offset 0 means empty" sentinel is free;
                // chunk 0 sits at slot 1, chunk 1 at slot 2.
                int[] syntheticChunkTable = new int[3 * PChunk.VOXEL_COUNT];
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        // local x = 4 in chunk 1 is world x = 20, between its
                        // center (24) and the light (2).
                        syntheticChunkTable[2 * PChunk.VOXEL_COUNT + (y * 16 + 4) * 16 + z] = -1;
                    }
                }
                int[] syntheticGrid = new int[SECTION_GRID_CELLS];
                // chunk (0,0,0) -> grid (32,32,32) -> slot 1; chunk (1,0,0) ->
                // grid (33,32,32) -> slot 2.
                syntheticGrid[(32 * 64 + 32) * 64 + 32] = PChunk.VOXEL_COUNT;
                syntheticGrid[(32 * 64 + 33) * 64 + 32] = 2 * PChunk.VOXEL_COUNT;

                try (
                    VulkanStorageBuffer syntheticChunkTableBuffer = VulkanStorageBuffer.create(
                        "photonics:self_test_synthetic_chunks", syntheticChunkTable.length * Integer.BYTES
                    );
                    VulkanStorageBuffer syntheticGridBuffer = VulkanStorageBuffer.create(
                        "photonics:self_test_synthetic_grid", syntheticGrid.length * Integer.BYTES
                    );
                    VulkanStorageBuffer syntheticLightsBuffer = VulkanStorageBuffer.create(
                        "photonics:self_test_synthetic_lights", 4 * Float.BYTES
                    );
                    VulkanStorageBuffer syntheticSectionLight = VulkanStorageBuffer.create(
                        "photonics:self_test_synthetic_light", SECTION_GRID_CELLS * 16
                    );
                    VulkanComputePipeline tracedPipeline = new VulkanComputePipeline(
                        "traced_light.comp", tracedLightSource(), 4
                    )
                ) {
                    var syntheticChunkBytes = MemoryUtil.memAlloc(syntheticChunkTable.length * Integer.BYTES);
                    var syntheticGridBytes = MemoryUtil.memAlloc(syntheticGrid.length * Integer.BYTES);
                    var syntheticLight = MemoryUtil.memAlloc(4 * Float.BYTES);
                    try {
                        syntheticChunkBytes.asIntBuffer().put(syntheticChunkTable);
                        syntheticGridBytes.asIntBuffer().put(syntheticGrid);
                        syntheticLight.asFloatBuffer().put(new float[] {2.0F, 8.0F, 8.0F, 200.0F});
                        encoder.writeToBuffer(syntheticChunkTableBuffer.slice(), syntheticChunkBytes);
                        encoder.writeToBuffer(syntheticGridBuffer.slice(), syntheticGridBytes);
                        encoder.writeToBuffer(syntheticLightsBuffer.slice(), syntheticLight);
                        encoder.writeToBuffer(syntheticSectionLight.slice(), syntheticLight);
                        tracedPipeline.dispatch(
                            SECTION_GRID_CELLS / 64 + 1, 1, 1,
                            syntheticChunkTableBuffer, syntheticGridBuffer, syntheticLightsBuffer, syntheticSectionLight
                        );
                        encoder.copyToBuffer(syntheticSectionLight.slice(), syntheticReadback.slice());
                    } finally {
                        MemoryUtil.memFree(syntheticChunkBytes);
                        MemoryUtil.memFree(syntheticGridBytes);
                        MemoryUtil.memFree(syntheticLight);
                    }
                }
            }
            RenderSystem.queueFencedTask(() -> finishGridProbe(gridReadback, checksumOccupied));
            RenderSystem.queueFencedTask(() -> finishShadowProbe(shadowReadback));
            RenderSystem.queueFencedTask(() -> finishTracedLight(tracedReadback));
            RenderSystem.queueFencedTask(() -> finishSyntheticOcclusion(syntheticReadback));
        } catch (RuntimeException | Error failure) {
            readback.close();
            gridReadback.close();
            shadowReadback.close();
            checksumReadback.close();
            fail(failure.toString());
            throw failure;
        }
        RenderSystem.queueFencedTask(() -> finish(checksumReadback, count, sections.checksum()));
    }

    private void finish(GpuBuffer readback, int sections, VoxelChecksum expected) {
        VoxelChecksum actual;
        try (readback) {
            try (var view = readback.map(true, false)) {
                var data = view.data().order(ByteOrder.nativeOrder());
                actual = new VoxelChecksum(data.getInt(0), data.getInt(Integer.BYTES));
            }
        }
        if (closed) return;
        if (!actual.equals(expected)) {
            fail("GPU read " + actual + " but the CPU holds " + expected);
            return;
        }
        status = Status.PASSED;
        detail = sections + " sections, " + actual.occupied() + " occupied voxels, hash "
            + Integer.toHexString(actual.hash());
        Photonics.info("Vulkan voxel self-test passed: {}.", detail);
    }

    private void finishGridProbe(GpuBuffer readback, int expectedOccupied) {
        try (readback) {
            try (var view = readback.map(true, false)) {
                var data = view.data().order(ByteOrder.nativeOrder());
                int occupied = data.getInt(0);
                int mismatch = data.getInt(Integer.BYTES);
                if (mismatch != 0) {
                    fail("Section grid probe found " + mismatch + " invalid section offsets");
                    return;
                }
                if (occupied != expectedOccupied) {
                    fail("Section grid re-summed " + occupied + " voxels but the chunk table holds "
                        + expectedOccupied);
                    return;
                }
                Photonics.info(
                    "Section grid probe passed: {} cells, {} voxels re-summed through the grid.",
                    SECTION_GRID_CELLS,
                    occupied
                );
            }
        }
    }

    private void finishShadowProbe(GpuBuffer readback) {
        try (readback) {
            try (var view = readback.map(true, false)) {
                var data = view.data().order(ByteOrder.nativeOrder());
                int visible = data.getInt(0);
                int occluded = data.getInt(Integer.BYTES);
                Photonics.info(
                    "Shadow probe: {} visible, {} occluded rays through the voxel grid.",
                    visible,
                    occluded
                );
                // Air is a positive entry and solid data is negative. If the
                // shader still treated every non-zero word as solid, every ray
                // would be occluded and visible would be zero.
                if (visible == 0) {
                    fail("Shadow probe occluded every ray, which means air is being read as solid");
                }
                if (occluded == 0 && visible == 0) {
                    fail("Shadow probe ran over an empty voxel grid");
                }
            }
        }
    }

    private void finishTracedLight(GpuBuffer readback) {
        try (readback) {
            long totalLight = 0L;
            long sectionsLit = 0L;
            try (var view = readback.map(true, false)) {
                var data = view.data().order(ByteOrder.nativeOrder()).asFloatBuffer();
                for (int i = 0; i < SECTION_GRID_CELLS; i++) {
                    int base = i * 4;
                    float r = data.get(base), g = data.get(base + 1), b = data.get(base + 2);
                    float reached = data.get(base + 3);
                    totalLight += Math.abs(r) + Math.abs(g) + Math.abs(b);
                    if (reached > 0.0f && (r != 0.0f || g != 0.0f || b != 0.0f)) sectionsLit++;
                }
            }
            Photonics.info(
                "Traced-light probe: {} sections, {} lit, total accumulated light {}.",
                SECTION_GRID_CELLS, sectionsLit, totalLight
            );
            if (sectionsLit == 0) {
                fail("Traced-light pass wrote no lit section: it does not consume the grid or the light buffer");
            }
        }
    }

    private void finishSyntheticOcclusion(GpuBuffer readback) {
        try (readback) {
            try (var view = readback.map(true, false)) {
                var data = view.data().order(ByteOrder.nativeOrder()).asFloatBuffer();
                // Grid index (x,y,z) = (y*64 + x)*64 + z. Chunk (0,0,0) is cell
                // (32,32,32), chunk (1,0,0) is cell (33,32,32). Each vec4 is
                // rgb = light, a = lights reached.
                int open = ((32 * 64 + 32) * 64 + 32) * 4;
                int walled = ((32 * 64 + 33) * 64 + 32) * 4;
                float openLight = data.get(open) + data.get(open + 1) + data.get(open + 2);
                float openReached = data.get(open + 3);
                float wallLight = data.get(walled) + data.get(walled + 1) + data.get(walled + 2);
                float wallReached = data.get(walled + 3);
                Photonics.info(
                    "Synthetic occlusion: open chunk light={} reached={}, walled chunk light={} reached={}.",
                    openLight, openReached, wallLight, wallReached
                );
                if (openReached <= 0.0f || openLight <= 0.0f) {
                    fail("Synthetic occlusion: the open chunk is not lit, so the traced pass is broken");
                }
                if (wallReached > 0.0f || wallLight > 0.0f) {
                    fail("Synthetic occlusion: the chunk behind the wall is lit, so occlusion is broken");
                }
            }
        }
    }

    private void fail(String reason) {
        status = Status.FAILED;
        detail = reason;
        Photonics.warn("Vulkan voxel self-test failed: {}", reason);
    }

    private static final int SECTION_GRID_CELLS = 64 * 64 * 64;

    private static String shadowProbeSource() {
        try (InputStream stream = VulkanVoxelSelfTest.class.getResourceAsStream(SHADOW_PROBE_SHADER)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + SHADOW_PROBE_SHADER);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String gridProbeSource() {
        try (InputStream stream = VulkanVoxelSelfTest.class.getResourceAsStream(GRID_PROBE_SHADER)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + GRID_PROBE_SHADER);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String tracedLightSource() {
        try (InputStream stream = VulkanVoxelSelfTest.class.getResourceAsStream(TRACED_LIGHT_SHADER)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + TRACED_LIGHT_SHADER);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static String source() {
        try (InputStream stream = VulkanVoxelSelfTest.class.getResourceAsStream(SHADER)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + SHADER);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public Status status() {
        return status;
    }

    public String detail() {
        return detail;
    }

    @Override
    public void close() {
        closed = true;
    }
}
