package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import net.irisshaders.iris.backend.ComputePipeline;
import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

final class IrisComputePipelineHandleTest {
    private static final RendererLifecycle.Capabilities CAPABILITIES =
        new RendererLifecycle.Capabilities(
            RendererLifecycle.Backend.VULKAN, true, true, true, true, true
        );

    @Test
    void dispatchesOnlyDuringItsActiveGenerationAndClosesDelegateOnce() {
        AtomicInteger dispatches = new AtomicInteger();
        AtomicInteger closes = new AtomicInteger();
        ComputePipeline delegate = proxy((proxy, method, args) -> switch (method.getName()) {
            case "dispatch" -> {
                dispatches.incrementAndGet();
                yield null;
            }
            case "close" -> {
                closes.incrementAndGet();
                yield null;
            }
            case "localSize" -> new Vector3i(8, 8, 1);
            default -> null;
        });

        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        long generation = lifecycle.begin(CAPABILITIES);
        IrisComputePipelineHandle handle =
            new IrisComputePipelineHandle(delegate, lifecycle, generation);
        lifecycle.own(handle);
        lifecycle.activate();

        handle.dispatch(new Vector3i(2, 3, 1), null);
        assertEquals(new Vector3i(8, 8, 1), handle.localSize());
        assertEquals(1, dispatches.get());

        lifecycle.close();
        handle.close();
        assertEquals(1, closes.get());
        assertThrows(IllegalStateException.class,
            () -> handle.dispatch(new Vector3i(1, 1, 1), null));
    }

    @Test
    void rejectsDispatchBeforeActivationAndNegativeWorkgroupCounts() {
        ComputePipeline delegate = proxy((proxy, method, args) -> null);
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        long generation = lifecycle.begin(CAPABILITIES);
        IrisComputePipelineHandle handle =
            new IrisComputePipelineHandle(delegate, lifecycle, generation);
        lifecycle.own(handle);

        assertThrows(IllegalStateException.class,
            () -> handle.dispatch(new Vector3i(1, 1, 1), null));

        lifecycle.activate();
        assertThrows(IllegalArgumentException.class,
            () -> handle.dispatch(new Vector3i(-1, 1, 1), null));
        lifecycle.close();
    }

    @Test
    void dispatchFailureFailsAndCleansTheRendererGeneration() {
        AtomicInteger closes = new AtomicInteger();
        ComputePipeline delegate = proxy((proxy, method, args) -> {
            if (method.getName().equals("dispatch")) {
                throw new IllegalStateException("compute dispatch failed");
            }
            if (method.getName().equals("close")) closes.incrementAndGet();
            return null;
        });
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        long generation = lifecycle.begin(CAPABILITIES);
        IrisComputePipelineHandle handle = new IrisComputePipelineHandle(delegate, lifecycle, generation);
        lifecycle.own(handle);
        lifecycle.activate();

        assertThrows(IllegalStateException.class,
            () -> handle.dispatch(new Vector3i(1, 1, 1), null));
        assertEquals(RendererLifecycle.State.FAILED, lifecycle.state());
        assertEquals(1, closes.get());
    }

    private static ComputePipeline proxy(java.lang.reflect.InvocationHandler handler) {
        return ComputePipeline.class.cast(Proxy.newProxyInstance(
            ComputePipeline.class.getClassLoader(),
            new Class<?>[] { ComputePipeline.class },
            handler
        ));
    }
}
