package at.redi2go.photonics.client.render.vulkan;

import at.redi2go.photonics.client.Photonics;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.shaderc.Shaderc;

/**
 * Compiles the fullscreen composite shaders to SPIR-V and holds the modules.
 * The composite reads the per-section light buffer written by
 * {@link VulkanTracedLightPass} and blends it onto the main color target.
 *
 * <p>This class compiles and owns the shader modules. It does not yet record a
 * draw: that needs a render-pass hook and a depth-texture binding, which are
 * not exposed to mods without a mixin into the level renderer's render pass.
 * The modules are ready for that hook; until it exists, {@link #draw()} is a
 * no-op so a missing hook cannot crash the client.
 */
public final class VulkanFullscreenComposite implements AutoCloseable {
    private static final String FRAGMENT = "/assets/photonics/shaders/fullscreen/traced_light.fsh";
    private static final String VERTEX = "/assets/photonics/shaders/fullscreen/traced_light.vsh";

    private final ByteBuffer fragmentSpirv;
    private final ByteBuffer vertexSpirv;
    private boolean closed;

    public VulkanFullscreenComposite() {
        fragmentSpirv = compile(FRAGMENT, Shaderc.shaderc_fragment_shader);
        vertexSpirv = compile(VERTEX, Shaderc.shaderc_vertex_shader);
    }

    /**
     * Records the fullscreen draw. Currently a no-op: the render-pass hook and
     * the depth-texture binding are not yet available. The SPIR-V is compiled
     * and held so the hook can bind it without recompiling.
     */
    public void draw() {
        if (closed) return;
        // The draw is intentionally not recorded yet. See the class javadoc.
    }

    public ByteBuffer fragmentSpirv() {
        return fragmentSpirv;
    }

    public ByteBuffer vertexSpirv() {
        return vertexSpirv;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        MemoryUtil.memFree(fragmentSpirv);
        MemoryUtil.memFree(vertexSpirv);
    }

    private static ByteBuffer compile(String resource, int kind) {
        String glsl = source(resource);
        long compiler = Shaderc.shaderc_compiler_initialize();
        long options = Shaderc.shaderc_compile_options_initialize();
        long result = 0L;
        ByteBuffer source = MemoryUtil.memUTF8(glsl, false);
        ByteBuffer file = MemoryUtil.memUTF8(resource);
        ByteBuffer entry = MemoryUtil.memUTF8("main");
        try {
            Shaderc.shaderc_compile_options_set_target_env(
                options, Shaderc.shaderc_target_env_vulkan, Shaderc.shaderc_env_version_vulkan_1_2
            );
            result = Shaderc.shaderc_compile_into_spv(compiler, source, kind, file, entry, options);
            if (Shaderc.shaderc_result_get_compilation_status(result)
                != Shaderc.shaderc_compilation_status_success) {
                throw new IllegalStateException(
                    "Could not compile " + resource + ": " + Shaderc.shaderc_result_get_error_message(result)
                );
            }
            ByteBuffer bytes = Shaderc.shaderc_result_get_bytes(result);
            ByteBuffer copy = MemoryUtil.memAlloc(bytes.remaining());
            MemoryUtil.memCopy(bytes, copy);
            return copy;
        } finally {
            if (result != 0L) Shaderc.shaderc_result_release(result);
            MemoryUtil.memFree(entry);
            MemoryUtil.memFree(file);
            MemoryUtil.memFree(source);
            Shaderc.shaderc_compile_options_release(options);
            Shaderc.shaderc_compiler_release(compiler);
        }
    }

    private static String source(String resource) {
        try (InputStream stream = VulkanFullscreenComposite.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IllegalStateException("Missing shader " + resource);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
