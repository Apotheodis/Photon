package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class StorageBufferCapacityTest {
    @Test
    void clampsRequestedCapacityToTheBackendLimit() {
        long vulkan128MiB = 128L * 1024L * 1024L;
        assertEquals(8188, StorageBufferCapacity.clamp(8192, 16_392, vulkan128MiB));
        assertEquals(4096, StorageBufferCapacity.clamp(4096, 16_392, vulkan128MiB));
    }

    @Test
    void supportsSmallerDevicesWithoutOverAllocating() {
        long vulkan64MiB = 64L * 1024L * 1024L;
        assertEquals(4096, StorageBufferCapacity.clamp(8192, 16_384, vulkan64MiB));
        assertEquals(2048, StorageBufferCapacity.clamp(8192, 32_768, vulkan64MiB));
    }

    @Test
    void rejectsInvalidOrImpossibleBufferRequests() {
        assertThrows(IllegalArgumentException.class,
            () -> StorageBufferCapacity.clamp(0, 16, 1024));
        assertThrows(IllegalArgumentException.class,
            () -> StorageBufferCapacity.clamp(16, 0, 1024));
        assertThrows(IllegalArgumentException.class,
            () -> StorageBufferCapacity.clamp(16, 32, 16));
    }
}
