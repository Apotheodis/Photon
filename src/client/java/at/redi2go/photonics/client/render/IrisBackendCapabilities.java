package at.redi2go.photonics.client.render;

import at.redi2go.photonics.client.Photonics;
import java.util.Objects;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.backend.RenderBackend;
import net.irisshaders.iris.opengl.GlRenderBackend;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;

/**
 * Probes Iris' OpenGL backend for the integer storage-image format used by
 * Photonics voxel/GI data. On Vulkan, VulkanCapabilities asks the game's
 * device directly instead. Must be called after Iris initializes its backend,
 * on the render thread with a current graphics context.
 */
public final class IrisBackendCapabilities {
    private IrisBackendCapabilities() {
    }

    public static long maxStorageBufferSize(RendererLifecycle lifecycle) {
        Objects.requireNonNull(lifecycle, "lifecycle").assertRenderThreadAccess();

        RenderBackend backend = Iris.getRenderBackend();
        if (backend instanceof GlRenderBackend) {
            return GL43C.glGetInteger64(GL43C.GL_MAX_SHADER_STORAGE_BLOCK_SIZE);
        }
        return 0L;
    }

    /** Allocates through Iris. Kept here so classes loaded without Iris never link against it. */
    public static GpuAllocator allocator(RendererLifecycle lifecycle) {
        return new IrisGpuResourceAllocator(Iris.getRenderBackend(), lifecycle);
    }

    public static RendererLifecycle.Capabilities probe(RendererLifecycle lifecycle) {
        Objects.requireNonNull(lifecycle, "lifecycle").assertRenderThreadAccess();

        final RenderBackend backend;
        try {
            backend = Iris.getRenderBackend();
        } catch (IllegalStateException notInitialized) {
            return unsupported(RendererLifecycle.Backend.UNKNOWN);
        }

        if (backend instanceof GlRenderBackend) {
            return probeOpenGl();
        }
        // Iris 1.12.3 for 26.3 also has a Vulkan backend; probe the active
        // Vulkan device directly when the OpenGL path is not in use.
        if (at.redi2go.photonics.client.render.vulkan.VulkanContext.deviceOrNull() != null) {
            return at.redi2go.photonics.client.render.vulkan.VulkanCapabilities.probe();
        }
        return unsupported(RendererLifecycle.Backend.UNKNOWN);
    }

    static RendererLifecycle.Capabilities fromOpenGlQueries(
        int formatSupported,
        int storageImageSupported,
        int atomicImageSupported
    ) {
        boolean storageImages = formatSupported != GL11C.GL_FALSE
            && storageImageSupported != GL11C.GL_FALSE;
        boolean atomicImages = storageImages && atomicImageSupported != GL11C.GL_FALSE;
        return new RendererLifecycle.Capabilities(
            RendererLifecycle.Backend.OPENGL,
            true,
            storageImages,
            atomicImages,
            true,
            true
        );
    }

    private static RendererLifecycle.Capabilities probeOpenGl() {
        int target = GL12C.GL_TEXTURE_3D;
        int format = GL30C.GL_R32UI;
        return fromOpenGlQueries(
            GL43C.glGetInternalformati(target, format, GL43C.GL_INTERNALFORMAT_SUPPORTED),
            GL43C.glGetInternalformati(target, format, GL43C.GL_SHADER_IMAGE_STORE),
            GL43C.glGetInternalformati(target, format, GL43C.GL_SHADER_IMAGE_ATOMIC)
        );
    }

    /** Logs backend, versions and capabilities so CI/parity rows get an evidence line. */
    public static void probeAndLog(RendererLifecycle lifecycle) {
        RendererLifecycle.Capabilities caps = probe(lifecycle);
        String versions;
        try {
            versions = "Iris=" + Iris.getVersion();
        } catch (Throwable t) {
            versions = "Iris=unknown";
        }
        Photonics.info("[photonics][caps] backend=" + caps.backend()
            + " maxStorageBufferBytes=" + maxStorageBufferSize(lifecycle)
            + " " + versions
            + " storageImages=" + caps.storageImages()
            + " atomicStorageImages=" + caps.atomicStorageImages()
            + " compute=" + caps.computeDispatch()
            + " barriers=" + caps.memoryBarriers());
    }

    private static RendererLifecycle.Capabilities unsupported(RendererLifecycle.Backend backend) {
        return new RendererLifecycle.Capabilities(backend, false, false, false, false, false);
    }
}
