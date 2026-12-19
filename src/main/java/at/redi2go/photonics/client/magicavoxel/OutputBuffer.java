package at.redi2go.photonics.client.magicavoxel;

import java.io.ByteArrayOutputStream;
import java.nio.ByteOrder;
import java.util.Objects;

/** Little-endian output cursor for MagicaVoxel chunks. */
public final class OutputBuffer {
    private final ByteArrayOutputStream array = new ByteArrayOutputStream();

    public OutputBuffer(ByteOrder order) {
        if (order != ByteOrder.LITTLE_ENDIAN) {
            throw new UnsupportedOperationException("Only little-endian VOX data is supported");
        }
    }

    public void put(byte value) {
        array.write(value);
    }

    public void putInt(int value) {
        array.write(value & 0xFF);
        array.write(value >>> 8 & 0xFF);
        array.write(value >>> 16 & 0xFF);
        array.write(value >>> 24 & 0xFF);
    }

    public void put(byte[] source) {
        Objects.requireNonNull(source, "source");
        array.writeBytes(source);
    }

    public void putInt(int[] source) {
        Objects.requireNonNull(source, "source");
        for (int value : source) putInt(value);
    }

    public byte[] array() {
        return array.toByteArray();
    }

    public int getIndex() {
        return array.size();
    }
}
