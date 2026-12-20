package at.redi2go.photonics.client.render;

/** Computes a safe element capacity for a backend-limited storage buffer. */
public final class StorageBufferCapacity {
    private StorageBufferCapacity() {
    }

    public static int clamp(int requestedCapacity, int bytesPerEntry, long maxBufferBytes) {
        if (requestedCapacity < 1) {
            throw new IllegalArgumentException("requestedCapacity must be positive");
        }
        if (bytesPerEntry < 1) {
            throw new IllegalArgumentException("bytesPerEntry must be positive");
        }
        if (maxBufferBytes < bytesPerEntry) {
            throw new IllegalArgumentException(
                "Storage-buffer limit " + maxBufferBytes
                    + " bytes cannot hold one " + bytesPerEntry + "-byte entry"
            );
        }

        long supportedCapacity = maxBufferBytes / bytesPerEntry;
        return (int) Math.min((long) requestedCapacity, supportedCapacity);
    }
}
