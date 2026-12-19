package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.irisshaders.iris.backend.IrisImage;
import net.irisshaders.iris.backend.RenderBackend;
import net.irisshaders.iris.gl.texture.TextureType;
import org.junit.jupiter.api.Test;

final class IrisGpuResourceAllocatorTest {
    private static final RendererLifecycle.Capabilities CAPABILITIES =
        new RendererLifecycle.Capabilities(
            RendererLifecycle.Backend.OPENGL, true, true, true, true, true
        );

    @Test
    void registersIrisImagesAndBuffersForLifecycleCleanup() {
        AtomicInteger closeCount = new AtomicInteger();
        IrisImage image = proxy(IrisImage.class, (proxy, method, args) -> {
            if (method.getName().equals("close")) closeCount.incrementAndGet();
            return defaultValue(method.getReturnType());
        });
        GpuBuffer buffer = proxy(GpuBuffer.class, (proxy, method, args) -> {
            if (method.getName().equals("close")) closeCount.incrementAndGet();
            return defaultValue(method.getReturnType());
        });
        RenderBackend backend = proxy(RenderBackend.class, (proxy, method, args) -> switch (method.getName()) {
            case "createImage" -> image;
            case "createStorageBuffer" -> buffer;
            default -> defaultValue(method.getReturnType());
        });

        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        lifecycle.begin(CAPABILITIES);
        IrisGpuResourceAllocator allocator = new IrisGpuResourceAllocator(backend, lifecycle);

        assertSame(image, allocator.createStorageImage(
            "Photonics voxel grid", TextureType.TEXTURE_3D, GpuFormat.R32_UINT, 16, 16, 16
        ));
        assertSame(buffer, allocator.createStorageBuffer("Photonics light data", 4096, null));

        lifecycle.activate();
        lifecycle.close();

        assertEquals(2, closeCount.get());
    }

    @Test
    void rejectsInvalidAllocationWithoutFailingTheRenderer() {
        RenderBackend backend = proxy(RenderBackend.class,
            (proxy, method, args) -> defaultValue(method.getReturnType()));
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        lifecycle.begin(CAPABILITIES);
        IrisGpuResourceAllocator allocator = new IrisGpuResourceAllocator(backend, lifecycle);

        assertThrows(IllegalArgumentException.class,
            () -> allocator.createStorageBuffer("invalid", 0, null));
        assertEquals(RendererLifecycle.State.INITIALIZING, lifecycle.state());
    }

    @Test
    void backendAllocationFailureFailsGenerationAndReleasesExistingResources() {
        AtomicInteger closed = new AtomicInteger();
        RenderBackend backend = proxy(RenderBackend.class, (proxy, method, args) -> {
            if (method.getName().equals("createImage")) {
                throw new IllegalStateException("image allocation failed");
            }
            return defaultValue(method.getReturnType());
        });
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        lifecycle.begin(CAPABILITIES);
        lifecycle.own(closed::incrementAndGet);
        IrisGpuResourceAllocator allocator = new IrisGpuResourceAllocator(backend, lifecycle);

        assertThrows(IllegalStateException.class, () -> allocator.createStorageImage(
            "Photonics voxel grid", TextureType.TEXTURE_3D, GpuFormat.R32_UINT, 16, 16, 16
        ));

        assertEquals(1, closed.get());
        assertEquals(RendererLifecycle.State.FAILED, lifecycle.state());
    }

    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler));
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0.0F;
        if (type == double.class) return 0.0D;
        return null;
    }
}
