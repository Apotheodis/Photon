package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.VoxelChecksum;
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
            encoder.copyToBuffer(result.slice(), readback.slice());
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
                 VulkanComputePipeline gridPipeline = new VulkanComputePipeline(
                     "section_grid_probe.comp", gridProbeSource(), SECTION_GRID_CELLS / 64 + 1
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
                } finally {
                    MemoryUtil.memFree(zeros);
                }
                gridPipeline.dispatch(
                    SECTION_GRID_CELLS / 64 + 1, 1, 1,
                    (VulkanGpuBuffer) world.chunkMemoryManager().buffer(),
                    grid, probeResult
                );
                encoder.copyToBuffer(probeResult.slice(), readback.slice());
            }
            RenderSystem.queueFencedTask(() -> finishGridProbe(readback, checksumOccupied));
        } catch (RuntimeException | Error failure) {
            readback.close();
            fail(failure.toString());
            throw failure;
        }
        RenderSystem.queueFencedTask(() -> finish(readback, count, sections.checksum()));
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

    private void fail(String reason) {
        status = Status.FAILED;
        detail = reason;
        Photonics.warn("Vulkan voxel self-test failed: {}", reason);
    }

    private static final int SECTION_GRID_CELLS = 64 * 64 * 64;

    private static String gridProbeSource() {
        try (InputStream stream = VulkanVoxelSelfTest.class.getResourceAsStream(GRID_PROBE_SHADER)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + GRID_PROBE_SHADER);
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
