package at.redi2go.photonics.client.render;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.nio.ByteBuffer;

@FunctionalInterface
public interface IrisBufferWriter {
    void write(GpuBuffer buffer, long offset, ByteBuffer data);
}
