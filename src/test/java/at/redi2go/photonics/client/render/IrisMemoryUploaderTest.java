package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

final class IrisMemoryUploaderTest {
    @Test
    void writesARegionAtItsAbsoluteGpuBufferOffset() {
        GpuBuffer buffer = buffer(64);
        AtomicInteger offset = new AtomicInteger(-1);
        AtomicInteger uploadedValue = new AtomicInteger();
        IrisMemoryUploader uploader = new IrisMemoryUploader(buffer, () -> true,
            (target, byteOffset, data) -> {
                assertSame(buffer, target);
                offset.set(Math.toIntExact(byteOffset));
                uploadedValue.set(data.getInt(0));
            });
        ByteBuffer data = ByteBuffer.allocateDirect(8);
        data.putInt(0, 0x12345678);
        data.putInt(4, 0x76543210);

        uploader.upload(12, data);

        assertEquals(12, offset.get());
        assertEquals(0x12345678, uploadedValue.get());
    }

    @Test
    void rejectsOffThreadAndOutOfBoundsUploads() {
        GpuBuffer buffer = buffer(16);
        IrisMemoryUploader offThread = new IrisMemoryUploader(buffer, () -> false,
            (target, offset, data) -> { });
        assertThrows(IllegalStateException.class,
            () -> offThread.upload(0, ByteBuffer.allocateDirect(4)));

        IrisMemoryUploader onThread = new IrisMemoryUploader(buffer, () -> true,
            (target, offset, data) -> { });
        assertThrows(IllegalArgumentException.class,
            () -> onThread.upload(14, ByteBuffer.allocateDirect(4)));
        assertThrows(IllegalArgumentException.class,
            () -> onThread.upload(0, ByteBuffer.allocateDirect(0)));
    }

    @Test
    void memoryManagerUsesBufferSizeAndClosesCpuArena() {
        IrisMemoryManager manager = new IrisMemoryManager(buffer(32));

        assertEquals(32, manager.memory().getCapacity());
        manager.close();
        assertThrows(IllegalStateException.class, () -> manager.memory().allocate(4));
    }

    private static GpuBuffer buffer(long size) {
        return GpuBuffer.class.cast(Proxy.newProxyInstance(
            GpuBuffer.class.getClassLoader(),
            new Class<?>[] { GpuBuffer.class },
            (proxy, method, args) -> method.getName().equals("size") ? size : null
        ));
    }
}
