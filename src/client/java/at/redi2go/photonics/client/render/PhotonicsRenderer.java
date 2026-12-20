package at.redi2go.photonics.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.rendering.world.BlockRegistry;
import at.redi2go.photonics.client.rendering.world.LightBinningSettings;
import at.redi2go.photonics.client.rendering.world.LightRegistry;
import at.redi2go.photonics.client.rendering.world.PBlock;
import at.redi2go.photonics.client.rendering.world.PChunk;
import at.redi2go.photonics.client.rendering.world.WorldRegistry;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.backend.IrisImage;
import net.irisshaders.iris.backend.RenderBackend;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.samplers.PackSamplers;
import java.util.concurrent.CompletableFuture;
import net.irisshaders.iris.pipeline.programs.ComputeProgram;

/**
 * Owns Photonics GPU resources for the lifetime of an Iris pipeline.
 * The first rendered frame validates a real Iris compute dispatch and storage-image write.
 */
public final class PhotonicsRenderer {
    private static final int MAX_LIGHTS = 4096;
    private static final int MAX_LIGHTS_PER_NODE = 16;
    private static final int LIGHT_NODE_SIZE = 8;
    private static final int LIGHT_WORLD_SIZE = 512;
    private static final int BLOCK_TABLE_CAPACITY = 8192;
    private static final int MAX_CHUNK_SECTIONS = 4096;

    private static final String COMPUTE_PROBE_SOURCE = """
        #version 430
        layout(local_size_x = 1, local_size_y = 1, local_size_z = 1) in;
        layout(r32ui) writeonly uniform uimage3D photonics_probe_image;
        void main() {
            imageStore(photonics_probe_image, ivec3(0), uvec4(0x50484F54u, 0u, 0u, 0u));
        }
        """;

    private static final RendererLifecycle LIFECYCLE =
        new RendererLifecycle(RenderSystem::isOnRenderThread);

    private static boolean pipelineAttempted;
    private static boolean computeProbeAttempted;
    private static boolean computeProbePassed;
    private static ComputeProgram computeProbeProgram;
    private static CompletableFuture<Void> computeProbePreparation;
    private static IrisGpuResourceAllocator allocator;
    private static LightRegistry lightRegistry;
    private static BlockRegistry blockRegistry;
    private static WorldRegistry worldRegistry;

    private PhotonicsRenderer() {
    }

    public static void onPipelineBegin() {
        LIFECYCLE.assertRenderThreadAccess();
        if (pipelineAttempted || LIFECYCLE.state() != RendererLifecycle.State.INACTIVE) {
            return;
        }
        pipelineAttempted = true;

        try {
            RendererLifecycle.Capabilities capabilities = IrisBackendCapabilities.probe(LIFECYCLE);
            long generation = LIFECYCLE.begin(capabilities);
            LIFECYCLE.activate();

            RenderBackend backend = Iris.getRenderBackend();
            long maxStorageBufferBytes = IrisBackendCapabilities.maxStorageBufferSize(LIFECYCLE);
            int blockTableCapacity = StorageBufferCapacity.clamp(
                BLOCK_TABLE_CAPACITY,
                PBlock.BYTE_SIZE,
                maxStorageBufferBytes
            );
            int chunkSectionCapacity = StorageBufferCapacity.clamp(
                MAX_CHUNK_SECTIONS,
                Math.multiplyExact(PChunk.VOXEL_COUNT, Integer.BYTES),
                maxStorageBufferBytes
            );
            allocator = new IrisGpuResourceAllocator(backend, LIFECYCLE);

            lightRegistry = LIFECYCLE.own(new LightRegistry(
                allocator,
                MAX_LIGHTS,
                new LightBinningSettings(
                    MAX_LIGHTS_PER_NODE,
                    LIGHT_NODE_SIZE,
                    LIGHT_WORLD_SIZE
                )
            ));

            IrisMemoryManager blockMemory = allocator.createMemoryManager(
                "photonics:block_table",
                Math.multiplyExact(blockTableCapacity, PBlock.BYTE_SIZE)
            );
            blockRegistry = LIFECYCLE.own(new BlockRegistry(
                blockMemory.memory(),
                lightRegistry::registerBlockState,
                false
            ));
            lightRegistry.setBlockRegistry(blockRegistry);
            worldRegistry = LIFECYCLE.own(new WorldRegistry(
                allocator,
                blockRegistry,
                lightRegistry,
                chunkSectionCapacity
            ));

            Photonics.info(
                "Iris {} backend passed Photonics GPU capability checks; registry generation {} is initialized "
                    + "(block table {}, max lights {}, spatial bins enabled, chunk capacity {}, "
                    + "max storage buffer {} bytes).",
                capabilities.backend(),
                generation,
                blockTableCapacity,
                MAX_LIGHTS,
                chunkSectionCapacity,
                maxStorageBufferBytes
            );
        } catch (RuntimeException | Error failure) {
            disablePipeline(failure);
        }

    }

    /**
     * Runs once after Iris begins frame resources, before the deferred world pass.
     */
    public static void onFrameStart(PackSamplers packSamplers) {
        if (LIFECYCLE.state() != RendererLifecycle.State.ACTIVE || computeProbeAttempted) {
            return;
        }
        LIFECYCLE.assertRenderThreadAccess();
        computeProbeAttempted = true;

        ComputeProgram program = null;
        boolean programOwned = false;
        try {
            if (packSamplers == null) {
                throw new IllegalStateException("Iris did not provide frame pack resources for the compute probe");
            }

            IrisImage probeImage = allocator.createStorageImage(
                "photonics:compute_probe_image",
                TextureType.TEXTURE_3D,
                GpuFormat.R32_UINT,
                1,
                1,
                1
            );

            program = new ComputeProgram(
                packSamplers,
                "photonics:compute_storage_image_probe",
                COMPUTE_PROBE_SOURCE
            );
            program.getSamplers().addImage(
                () -> probeImage,
                InternalTextureFormat.R32UI,
                "photonics_probe_image"
            );
            program.getSamplers().finish();
            LIFECYCLE.own(program);
            programOwned = true;

            computeProbeProgram = program;
            Photonics.info(
                "Photonics GPU compute probe compilation scheduled on {}.",
                LIFECYCLE.capabilities().backend()
            );
            computeProbePreparation = CompletableFuture.runAsync(program::prepare);
        } catch (RuntimeException | Error failure) {
            if (program != null && !programOwned) {
                try {
                    program.close();
                } catch (RuntimeException cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            disablePipeline(failure);
        }
    }

    /**
     * Dispatches only from CompositeRenderer.renderAll, where Iris has an active frame command context.
     * The compile future is polled rather than joined until it has completed.
     */
    public static void dispatchComputeProbeIfReady() {
        if (LIFECYCLE.state() != RendererLifecycle.State.ACTIVE
            || !computeProbeAttempted
            || computeProbePassed
            || computeProbePreparation == null
            || !computeProbePreparation.isDone()) {
            return;
        }
        LIFECYCLE.assertRenderThreadAccess();
        try {
            computeProbePreparation.join();
            if (computeProbeProgram == null) {
                throw new IllegalStateException("Iris compute probe program was released before dispatch");
            }
            computeProbeProgram.dispatch(1, 1);
            computeProbePassed = true;
            Photonics.info(
                "Photonics GPU compute probe passed on {}: Iris compiled and dispatched a compute "
                    + "shader that wrote to a 3D R32_UINT storage image.",
                LIFECYCLE.capabilities().backend()
            );
        } catch (RuntimeException | Error failure) {
            disablePipeline(unwrapFailure(failure));
        }
    }

    private static Throwable unwrapFailure(Throwable failure) {
        Throwable current = failure;
        while ((current instanceof java.util.concurrent.CompletionException
            || current instanceof java.util.concurrent.ExecutionException) && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static void disablePipeline(Throwable failure) {
        if (LIFECYCLE.state() == RendererLifecycle.State.INITIALIZING
            || LIFECYCLE.state() == RendererLifecycle.State.ACTIVE) {
            try {
                LIFECYCLE.fail(failure);
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
        }
        allocator = null;
        lightRegistry = null;
        blockRegistry = null;
        worldRegistry = null;
        computeProbeProgram = null;
        computeProbePreparation = null;
        Photonics.error("Photonics renderer initialization or GPU compute validation failed", failure);
    }

    public static void onPipelineDestroy() {
        LIFECYCLE.assertRenderThreadAccess();
        pipelineAttempted = false;
        computeProbeAttempted = false;
        computeProbePassed = false;
        computeProbeProgram = null;
        computeProbePreparation = null;
        try {
            LIFECYCLE.close();
        } catch (RuntimeException failure) {
            Photonics.error("Could not fully dispose the Photonics renderer lifecycle", failure);
        } finally {
            allocator = null;
            lightRegistry = null;
            blockRegistry = null;
            worldRegistry = null;
        }
    }

    public static void onClientStopping() {
        onPipelineDestroy();
    }

    public static RendererLifecycle lifecycle() {
        return LIFECYCLE;
    }

    public static IrisGpuResourceAllocator allocator() {
        return allocator;
    }

    public static LightRegistry lightRegistry() {
        return lightRegistry;
    }

    public static BlockRegistry blockRegistry() {
        return blockRegistry;
    }

    public static WorldRegistry worldRegistry() {
        return worldRegistry;
    }

    public static boolean computeProbeAttempted() {
        return computeProbeAttempted;
    }

    public static boolean computeProbePassed() {
        return computeProbePassed;
    }
}
