package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

final class RendererLifecycleTest {
    private static final RendererLifecycle.Capabilities OPENGL =
        new RendererLifecycle.Capabilities(
            RendererLifecycle.Backend.OPENGL, true, true, true, true, true
        );

    @Test
    void initializesActivatesAndInvalidatesStaleGenerationsOnClose() {
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);

        long first = lifecycle.begin(OPENGL);
        assertEquals(RendererLifecycle.State.INITIALIZING, lifecycle.state());
        assertTrue(lifecycle.isCurrentGeneration(first));

        lifecycle.activate();
        assertEquals(RendererLifecycle.State.ACTIVE, lifecycle.state());
        assertTrue(lifecycle.isCurrentGeneration(first));

        lifecycle.close();
        assertEquals(RendererLifecycle.State.INACTIVE, lifecycle.state());
        assertFalse(lifecycle.isCurrentGeneration(first));
        assertTrue(lifecycle.generation() > first);
    }

    @Test
    void closesOwnedResourcesInReverseOrderAndContinuesAfterFailure() {
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        List<Integer> closed = new ArrayList<>();
        lifecycle.begin(OPENGL);
        lifecycle.own(() -> closed.add(1));
        lifecycle.own(() -> {
            closed.add(2);
            throw new Exception("resource two failed");
        });
        lifecycle.own(() -> closed.add(3));
        lifecycle.activate();

        IllegalStateException failure =
            assertThrows(IllegalStateException.class, lifecycle::close);

        assertEquals(List.of(3, 2, 1), closed);
        assertEquals(RendererLifecycle.State.FAILED, lifecycle.state());
        assertNotNull(failure.getCause());
        assertEquals(1, failure.getCause().getSuppressed().length == 0 ? 0 : 1);
    }

    @Test
    void failedInitializationRejectsIncompleteBackendCapabilities() {
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        RendererLifecycle.Capabilities incomplete =
            new RendererLifecycle.Capabilities(
                RendererLifecycle.Backend.VULKAN, true, true, false, true, true
            );

        IllegalStateException failure =
            assertThrows(IllegalStateException.class, () -> lifecycle.begin(incomplete));

        assertTrue(failure.getMessage().contains("atomic storage-image operations"));
        assertEquals(RendererLifecycle.State.FAILED, lifecycle.state());
        assertEquals(null, lifecycle.capabilities());
    }

    @Test
    void failureClosesResourcesAndInvalidatesGeneration() {
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);
        AtomicBoolean closed = new AtomicBoolean();
        long generation = lifecycle.begin(OPENGL);
        lifecycle.own(() -> closed.set(true));

        lifecycle.fail(new IllegalStateException("pipeline initialization failed"));

        assertTrue(closed.get());
        assertEquals(RendererLifecycle.State.FAILED, lifecycle.state());
        assertFalse(lifecycle.isCurrentGeneration(generation));
        assertEquals("pipeline initialization failed", lifecycle.failure().getMessage());
    }

    @Test
    void rejectsLifecycleChangesOffRenderThread() {
        RendererLifecycle lifecycle = new RendererLifecycle(() -> false);

        assertThrows(IllegalStateException.class, () -> lifecycle.begin(OPENGL));
        assertEquals(RendererLifecycle.State.INACTIVE, lifecycle.state());
    }

    @Test
    void closeIsIdempotentWhenInactive() {
        RendererLifecycle lifecycle = new RendererLifecycle(() -> true);

        lifecycle.close();
        lifecycle.close();

        assertEquals(RendererLifecycle.State.INACTIVE, lifecycle.state());
    }
}
