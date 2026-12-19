package at.redi2go.photonics.client.render;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Backend-neutral owner for Photonics renderer resources.
 *
 * <p>This class deliberately does not discover or create GPU objects. Iris owns
 * backend selection and GPU submission; a future adapter must supply verified
 * capabilities and register only resources that Photonics itself owns.</p>
 */
public final class RendererLifecycle implements AutoCloseable {
    public enum State {
        INACTIVE,
        INITIALIZING,
        ACTIVE,
        DISPOSING,
        FAILED
    }

    public enum Backend {
        OPENGL,
        VULKAN,
        UNKNOWN
    }

    /**
     * Minimum feature set required by the planned voxel/GI renderer.
     * Capability detection belongs to a backend adapter, not this controller.
     */
    public record Capabilities(
        Backend backend,
        boolean storageBuffers,
        boolean storageImages,
        boolean atomicStorageImages,
        boolean computeDispatch,
        boolean memoryBarriers
    ) {
        public Capabilities {
            Objects.requireNonNull(backend, "backend");
        }

        public List<String> missingRequirements() {
            List<String> missing = new ArrayList<>();
            if (backend == Backend.UNKNOWN) missing.add("known GPU backend");
            if (!storageBuffers) missing.add("storage buffers");
            if (!storageImages) missing.add("storage images");
            if (!atomicStorageImages) missing.add("atomic storage-image operations");
            if (!computeDispatch) missing.add("compute dispatch");
            if (!memoryBarriers) missing.add("GPU memory barriers");
            return List.copyOf(missing);
        }

        public boolean supportsPhotonicsRenderer() {
            return missingRequirements().isEmpty();
        }
    }

    private final BooleanSupplier renderThreadCheck;
    private final Deque<AutoCloseable> ownedResources = new ArrayDeque<>();

    private State state = State.INACTIVE;
    private long generation;
    private Throwable failure;
    private Capabilities capabilities;

    public RendererLifecycle(BooleanSupplier renderThreadCheck) {
        this.renderThreadCheck = Objects.requireNonNull(renderThreadCheck, "renderThreadCheck");
    }

    /**
     * Starts a new generation after verifying the backend's required features.
     * The caller must invoke this on the render thread.
     */
    public long begin(Capabilities requestedCapabilities) {
        assertRenderThread();
        Objects.requireNonNull(requestedCapabilities, "requestedCapabilities");
        if (state != State.INACTIVE && state != State.FAILED) {
            throw new IllegalStateException("Cannot initialize renderer while state is " + state);
        }

        state = State.INITIALIZING;
        generation++;
        failure = null;
        capabilities = requestedCapabilities;

        List<String> missing = requestedCapabilities.missingRequirements();
        if (!missing.isEmpty()) {
            failure = new IllegalStateException(
                "Unsupported " + requestedCapabilities.backend() + " renderer capabilities: "
                    + String.join(", ", missing)
            );
            state = State.FAILED;
            capabilities = null;
            throw (IllegalStateException) failure;
        }
        return generation;
    }

    /** Verifies that a GPU allocation can safely be started on this thread. */
    public void assertCanOwnResources() {
        assertRenderThread();
        if (state != State.INITIALIZING && state != State.ACTIVE) {
            throw new IllegalStateException("Cannot own renderer resources while state is " + state);
        }
    }

    /** Verifies render-thread access without requiring an active generation. */
    public void assertRenderThreadAccess() {
        assertRenderThread();
    }

    /** Verifies that render callbacks may use the current generation. */
    public void assertActive() {
        assertRenderThread();
        if (state != State.ACTIVE) {
            throw new IllegalStateException("Renderer is not active (state: " + state + ")");
        }
    }

    /** Registers a Photonics-owned resource for reverse-order cleanup. */
    public <T extends AutoCloseable> T own(T resource) {
        assertCanOwnResources();
        ownedResources.push(Objects.requireNonNull(resource, "resource"));
        return resource;
    }

    /** Marks the current generation ready for render callbacks. */
    public void activate() {
        assertRenderThread();
        if (state != State.INITIALIZING) {
            throw new IllegalStateException("Cannot activate renderer while state is " + state);
        }
        state = State.ACTIVE;
    }

    /**
     * Marks initialization or rendering as failed and releases all owned
     * resources. Cleanup continues even if an individual resource throws.
     */
    public void fail(Throwable cause) {
        assertRenderThread();
        Objects.requireNonNull(cause, "cause");
        if (state != State.INITIALIZING && state != State.ACTIVE) {
            throw new IllegalStateException("Cannot fail renderer while state is " + state);
        }

        state = State.DISPOSING;
        Throwable cleanupFailure = releaseResources();
        if (cleanupFailure != null) cause.addSuppressed(cleanupFailure);
        failure = cause;
        capabilities = null;
        generation++;
        state = State.FAILED;
    }

    /** Returns whether an async result still belongs to the current generation. */
    public boolean isCurrentGeneration(long candidate) {
        return candidate == generation
            && (state == State.INITIALIZING || state == State.ACTIVE);
    }

    public State state() {
        return state;
    }

    public long generation() {
        return generation;
    }

    public Throwable failure() {
        return failure;
    }

    public Capabilities capabilities() {
        return capabilities;
    }

    /**
     * Releases resources in reverse registration order. Repeated calls are
     * safe; a cleanup failure is retained and reported after all closes run.
     */
    @Override
    public void close() {
        assertRenderThread();
        if (state == State.INACTIVE) return;
        if (state == State.DISPOSING) return;

        state = State.DISPOSING;
        Throwable cleanupFailure = releaseResources();
        capabilities = null;
        generation++;
        if (cleanupFailure == null) {
            failure = null;
            state = State.INACTIVE;
            return;
        }

        failure = cleanupFailure;
        state = State.FAILED;
        throw new IllegalStateException("Photonics renderer resource cleanup failed", cleanupFailure);
    }

    private Throwable releaseResources() {
        Throwable firstFailure = null;
        while (!ownedResources.isEmpty()) {
            try {
                ownedResources.pop().close();
            } catch (Throwable exception) {
                if (firstFailure == null) {
                    firstFailure = exception;
                } else {
                    firstFailure.addSuppressed(exception);
                }
            }
        }
        return firstFailure;
    }

    private void assertRenderThread() {
        if (!renderThreadCheck.getAsBoolean()) {
            throw new IllegalStateException("Photonics renderer lifecycle must run on the render thread");
        }
    }
}
