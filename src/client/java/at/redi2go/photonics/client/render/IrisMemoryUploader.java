package at.redi2go.photonics.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryUploader;
import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/** Uploads CPU staging regions through the RenderPearl command-encoder API. */
public final class IrisMemoryUploader implements MemoryUploader {
    private final GpuBuffer buffer;
    private final BooleanSupplier renderThreadCheck;
    private final IrisBufferWriter writer;

    public IrisMemoryUploader(GpuBuffer buffer) {
        this(buffer, RenderSystem::isOnRenderThread, IrisMemoryUploader::writeWithIris);
    }

    IrisMemoryUploader(
        GpuBuffer buffer,
        BooleanSupplier renderThreadCheck,
        IrisBufferWriter writer
    ) {
        this.buffer = Objects.requireNonNull(buffer, "buffer");
        this.renderThreadCheck = Objects.requireNonNull(renderThreadCheck, "renderThreadCheck");
        this.writer = Objects.requireNonNull(writer, "writer");
    }

    @Override
    public void upload(int byteOffset, ByteBuffer data) {
        Objects.requireNonNull(data, "data");
        if (!renderThreadCheck.getAsBoolean()) {
            throw new IllegalStateException("Iris GPU buffer uploads must run on the render thread");
        }

        ByteBuffer source = data.asReadOnlyBuffer();
        int length = source.remaining();
        if (byteOffset < 0 || length < 1 || (long) byteOffset + length > buffer.size()) {
            throw new IllegalArgumentException("Upload range is outside the Iris storage buffer");
        }

        writer.write(buffer, byteOffset, source);
    }

    private static void writeWithIris(GpuBuffer buffer, long offset, ByteBuffer data) {
        RenderSystem.getDevice().createCommandEncoder()
            .writeToBuffer(buffer.slice(offset, data.remaining()), data);
    }
}
