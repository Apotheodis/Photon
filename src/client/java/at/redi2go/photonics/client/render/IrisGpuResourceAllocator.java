package at.redi2go.photonics.client.render;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import java.util.Objects;
import net.irisshaders.iris.backend.ComputePipeline;
import net.irisshaders.iris.backend.IrisImage;
import net.irisshaders.iris.backend.RenderBackend;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.pipeline.transform.PatchedShader;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

/**
 * Allocates only Photonics-owned GPU resources through Iris' active backend.
 *
 * <p>Iris retains ownership of its render targets, passes, samplers, and
 * pipeline resources. This allocator intentionally exposes only private
 * storage images and storage buffers for Photonics work.</p>
 */
public final class IrisGpuResourceAllocator implements GpuAllocator {
    private final RenderBackend backend;
    private final RendererLifecycle lifecycle;

    public IrisGpuResourceAllocator(RenderBackend backend, RendererLifecycle lifecycle) {
        this.backend = Objects.requireNonNull(backend, "backend");
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
    }

    public IrisImage createStorageImage(
        String name,
        TextureType type,
        GpuFormat format,
        int width,
        int height,
        int depth
    ) {
        requireName(name);
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(format, "format");
        if (width < 1 || height < 1 || depth < 1) {
            throw new IllegalArgumentException("Storage image dimensions must all be positive");
        }

        lifecycle.assertCanOwnResources();
        IrisImage image;
        try {
            image = Objects.requireNonNull(
                backend.createImage(name, type, format, width, height, depth, true),
                "Iris backend returned a null storage image"
            );
        } catch (RuntimeException | Error failure) {
            lifecycle.fail(failure);
            throw failure;
        }
        return lifecycle.own(image);
    }

    @Override
    public GpuBuffer createStorageBuffer(String name, long size, byte[] initialData) {
        requireName(name);
        if (size < 1) {
            throw new IllegalArgumentException("Storage buffer size must be positive");
        }
        if (initialData != null && initialData.length > size) {
            throw new IllegalArgumentException("Initial storage buffer data exceeds allocation size");
        }

        lifecycle.assertCanOwnResources();
        GpuBuffer buffer;
        try {
            buffer = Objects.requireNonNull(
                backend.createStorageBuffer(name, size, initialData),
                "Iris backend returned a null storage buffer"
            );
        } catch (RuntimeException | Error failure) {
            lifecycle.fail(failure);
            throw failure;
        }
        lifecycle.own(() -> buffer.close());
        return buffer;
    }

    @Override
    public IrisMemoryManager createMemoryManager(String name, int byteCapacity) {
        if (byteCapacity < 1) throw new IllegalArgumentException("Memory arena capacity must be positive");
        GpuBuffer buffer = createStorageBuffer(name, byteCapacity, null);
        try {
            return lifecycle.own(new IrisMemoryManager(buffer));
        } catch (RuntimeException | Error failure) {
            lifecycle.fail(failure);
            throw failure;
        }
    }

    public ComputePipeline createComputePipeline(
        String name,
        PatchedShader source,
        ProgramSamplers resources,
        DrawUniforms uniforms
    ) {
        requireName(name);
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(resources, "resources");
        Objects.requireNonNull(uniforms, "uniforms");
        lifecycle.assertCanOwnResources();

        ComputePipeline pipeline;
        try {
            pipeline = Objects.requireNonNull(
                backend.createComputePipeline(name, source, resources, uniforms),
                "Iris backend returned a null compute pipeline"
            );
        } catch (RuntimeException | Error failure) {
            lifecycle.fail(failure);
            throw failure;
        }

        return lifecycle.own(new IrisComputePipelineHandle(
            pipeline, lifecycle, lifecycle.generation()
        ));
    }

    private static void requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("GPU resource name must not be blank");
        }
    }
}
