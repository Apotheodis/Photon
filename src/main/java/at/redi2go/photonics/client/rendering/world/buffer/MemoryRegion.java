package at.redi2go.photonics.client.rendering.world.buffer;

import java.nio.ByteBuffer;
import java.util.Objects;

/** A bounded view into one memory arena allocation. */
public final class MemoryRegion {
    private final ByteBuffer buffer;
    final Object ownerToken;
    public final int begin;
    public final int end;
    public volatile boolean allocated = true;

    MemoryRegion(ByteBuffer buffer, int begin, int end, Object ownerToken) {
        this.buffer = Objects.requireNonNull(buffer, "buffer");
        this.begin = begin;
        this.end = end;
        this.ownerToken = Objects.requireNonNull(ownerToken, "ownerToken");
        if (begin < 0 || end < begin || buffer.capacity() != end - begin) {
            throw new IllegalArgumentException("Memory region bounds do not match its buffer");
        }
    }

    public int size() {
        return end - begin;
    }

    public ByteBuffer getBuffer() {
        return buffer.duplicate().order(buffer.order());
    }
}
