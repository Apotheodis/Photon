package at.redi2go.photonics.client.render;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import net.irisshaders.iris.backend.ComputePipeline;
import net.irisshaders.iris.shaderpack.FilledIndirectPointer;
import org.joml.Vector3i;

/**
 * Generation-bound handle for an Iris compute pipeline created by Photonics.
 * Dispatch is permitted only while the owning renderer generation is active.
 */
public final class IrisComputePipelineHandle implements ComputePipeline {
    private final ComputePipeline delegate;
    private final RendererLifecycle lifecycle;
    private final long generation;
    private final AtomicBoolean closed = new AtomicBoolean();

    public IrisComputePipelineHandle(
        ComputePipeline delegate,
        RendererLifecycle lifecycle,
        long generation
    ) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
        this.generation = generation;
    }

    @Override
    public Vector3i localSize() {
        assertCurrent();
        try {
            return delegate.localSize();
        } catch (RuntimeException | Error failure) {
            failGeneration(failure);
            throw failure;
        }
    }

    @Override
    public void dispatch(Vector3i groups, FilledIndirectPointer indirect) {
        lifecycle.assertActive();
        assertCurrent();
        Objects.requireNonNull(groups, "groups");
        if (groups.x < 0 || groups.y < 0 || groups.z < 0) {
            throw new IllegalArgumentException("Compute workgroup counts must not be negative");
        }

        try {
            delegate.dispatch(groups, indirect);
        } catch (RuntimeException | Error failure) {
            failGeneration(failure);
            throw failure;
        }
    }

    @Override
    public void close() {
        lifecycle.assertRenderThreadAccess();
        if (closed.compareAndSet(false, true)) {
            delegate.close();
        }
    }

    private void assertCurrent() {
        lifecycle.assertRenderThreadAccess();
        if (closed.get() || !lifecycle.isCurrentGeneration(generation)) {
            throw new IllegalStateException("Compute pipeline belongs to an inactive renderer generation");
        }
    }

    private void failGeneration(Throwable failure) {
        if (lifecycle.isCurrentGeneration(generation)) {
            lifecycle.fail(failure);
        }
    }
}
