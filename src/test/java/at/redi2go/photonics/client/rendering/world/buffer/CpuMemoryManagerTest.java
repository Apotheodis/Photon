package at.redi2go.photonics.client.rendering.world.buffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

final class CpuMemoryManagerTest {
    @Test
    void reusesFreedRegionsOfTheSameSize() {
        CpuMemoryManager manager = new CpuMemoryManager(32);
        MemoryRegion first = manager.allocate(8);
        MemoryRegion second = manager.allocate(4);
        first.getBuffer().putInt(0, 1234);

        manager.free(first);
        MemoryRegion reused = manager.allocate(8);

        assertSame(first, reused);
        assertEquals(first.begin, reused.begin);
        assertEquals(1234, reused.getBuffer().getInt(0));
        manager.free(reused);
        manager.free(second);
        manager.close();
    }

    @Test
    void subArenaUsesParentRangeAndReturnsItWhenClosed() {
        CpuMemoryManager parent = new CpuMemoryManager(32);
        MemoryManager child = parent.allocateRegion(16);
        MemoryRegion childRegion = child.allocate(8);
        childRegion.getBuffer().putInt(0, 77);
        int childStart = childRegion.begin;

        child.free(childRegion);
        child.close();

        MemoryRegion reused = parent.allocate(16);
        assertEquals(childStart, reused.begin);
        parent.free(reused);
        parent.close();
    }

    @Test
    void uploadsPriorityFirstInConfiguredBatches() {
        List<Integer> offsets = new ArrayList<>();
        List<Integer> completed = new ArrayList<>();
        CpuMemoryManager manager = new CpuMemoryManager(32,
            (offset, data) -> offsets.add(offset));
        MemoryRegion lowRegion = manager.allocate(4);
        MemoryRegion highRegion = manager.allocate(4);
        RecordingOwner low = new RecordingOwner(1, lowRegion, completed);
        RecordingOwner high = new RecordingOwner(2, highRegion, completed);
        manager.setUploadBatchSize(1);

        manager.queueUpload(low);
        manager.queueUploadPriority(high);

        assertFalse(manager.upload());
        assertEquals(List.of(highRegion.begin), offsets);
        assertEquals(List.of(2), completed);
        assertTrue(manager.upload());
        assertEquals(List.of(highRegion.begin, lowRegion.begin), offsets);
        assertEquals(List.of(2, 1), completed);

        manager.free(lowRegion);
        manager.free(highRegion);
        manager.close();
    }

    @Test
    void failedUploadIsRequeuedForRetry() {
        AtomicInteger attempts = new AtomicInteger();
        CpuMemoryManager manager = new CpuMemoryManager(16, (offset, data) -> {
            if (attempts.getAndIncrement() == 0) throw new IllegalStateException("upload failed");
        });
        MemoryRegion region = manager.allocate(4);
        RecordingOwner owner = new RecordingOwner(1, region, new ArrayList<>());
        manager.queueUpload(owner);

        assertThrows(IllegalStateException.class, manager::upload);
        assertEquals(1, manager.pendingUploadCount());
        assertTrue(manager.upload());
        assertEquals(2, attempts.get());

        manager.free(region);
        manager.close();
    }

    @Test
    void doesNotPretendToUploadWhenNoBackendUploaderIsConfigured() {
        CpuMemoryManager manager = new CpuMemoryManager(16);
        MemoryRegion region = manager.allocate(4);
        RecordingOwner owner = new RecordingOwner(1, region, new ArrayList<>());
        manager.queueUpload(owner);

        assertThrows(IllegalStateException.class, manager::upload);
        assertEquals(1, manager.pendingUploadCount());

        manager.free(region);
        manager.close();
    }

    @Test
    void rejectsForeignDoubleFreedAndLiveOnCloseRegions() {
        CpuMemoryManager first = new CpuMemoryManager(16);
        CpuMemoryManager second = new CpuMemoryManager(16);
        MemoryRegion region = first.allocate(4);

        assertThrows(IllegalArgumentException.class, () -> second.free(region));
        assertThrows(IllegalStateException.class, first::close);
        first.free(region);
        assertThrows(IllegalStateException.class, () -> first.free(region));

        first.close();
        second.close();
    }

    private static final class RecordingOwner implements MemoryOwner {
        private final int id;
        private final MemoryRegion region;
        private final List<Integer> completed;

        private RecordingOwner(int id, MemoryRegion region, List<Integer> completed) {
            this.id = id;
            this.region = region;
            this.completed = completed;
        }

        @Override public void allocate(MemoryManager manager) { throw new UnsupportedOperationException(); }
        @Override public void free(MemoryManager manager) { manager.free(region); }
        @Override public boolean update(MemoryManager manager) { return false; }
        @Override public void afterUpload() { completed.add(id); }
        @Override public int getSize() { return region.size(); }
        @Override public MemoryRegion getMemory() { return region; }
    }
}
