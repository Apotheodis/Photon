package at.redi2go.photonics.client.rendering.world.buffer;

import java.nio.ByteBuffer;

@FunctionalInterface
public interface MemoryUploader {
    MemoryUploader NO_OP = (offset, data) -> { };

    /** Uploads a read-only view of a region at its absolute arena byte offset. */
    void upload(int byteOffset, ByteBuffer data);
}
