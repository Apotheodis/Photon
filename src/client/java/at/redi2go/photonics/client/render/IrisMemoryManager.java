package at.redi2go.photonics.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import at.redi2go.photonics.client.rendering.world.buffer.CpuMemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryManager;
import java.util.Objects;

/**
 * Couples a Photonics CPU staging arena to one GPU storage buffer.
 * The renderer lifecycle owns both this manager and the GPU buffer; this
 * manager closes only its CPU arena.
 */
public final class IrisMemoryManager implements AutoCloseable {
    private final GpuBuffer buffer;
    private final CpuMemoryManager staging;

    public IrisMemoryManager(GpuBuffer buffer) {
        this.buffer = Objects.requireNonNull(buffer, "buffer");
        this.staging = new CpuMemoryManager(
            Math.toIntExact(buffer.size()),
            new IrisMemoryUploader(buffer)
        );
    }

    public MemoryManager memory() {
        return staging;
    }

    public GpuBuffer buffer() {
        return buffer;
    }

    public boolean upload() {
        return staging.upload();
    }

    public boolean hasPendingUploads() {
        return staging.pendingUploadCount() > 0;
    }

    @Override
    public void close() {
        staging.close();
    }
}
