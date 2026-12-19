package at.redi2go.photonics.client.magicavoxel;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;

/** Bounds-checked little-endian input cursor for MagicaVoxel chunks. */
public final class InputBuffer {
    private final ByteBuffer buffer;

    public InputBuffer(ByteOrder order, byte[] array) {
        if (order != ByteOrder.LITTLE_ENDIAN) {
            throw new UnsupportedOperationException("Only little-endian VOX data is supported");
        }
        this.buffer = ByteBuffer.wrap(Objects.requireNonNull(array, "array")).order(order);
    }

    public byte get() {
        if (!buffer.hasRemaining()) throw new BufferUnderflowException();
        return buffer.get();
    }

    public int getInt() {
        if (buffer.remaining() < Integer.BYTES) throw new BufferUnderflowException();
        return buffer.getInt();
    }

    public void get(byte[] destination) {
        Objects.requireNonNull(destination, "destination");
        if (buffer.remaining() < destination.length) throw new BufferUnderflowException();
        buffer.get(destination);
    }

    public void getInt(int[] destination) {
        Objects.requireNonNull(destination, "destination");
        if (buffer.remaining() < Math.multiplyExact(destination.length, Integer.BYTES)) {
            throw new BufferUnderflowException();
        }
        for (int i = 0; i < destination.length; i++) destination[i] = buffer.getInt();
    }

    public InputBuffer slice(int length) {
        if (length < 0 || length > buffer.remaining()) throw new BufferUnderflowException();
        byte[] bytes = new byte[length];
        buffer.get(bytes);
        return new InputBuffer(ByteOrder.LITTLE_ENDIAN, bytes);
    }

    public boolean isAvailable() {
        return buffer.hasRemaining();
    }

    public int available() {
        return buffer.remaining();
    }

    public void skipRemaining() {
        buffer.position(buffer.limit());
    }

    public int getIndex() {
        return buffer.position();
    }
}
