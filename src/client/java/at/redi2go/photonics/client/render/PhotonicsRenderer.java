package at.redi2go.photonics.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.rendering.world.BlockRegistry;
import at.redi2go.photonics.client.rendering.world.LightBinningSettings;
import at.redi2go.photonics.client.rendering.world.LightRegistry;
import at.redi2go.photonics.client.rendering.world.PBlock;
import at.redi2go.photonics.client.rendering.world.PChunk;
import at.redi2go.photonics.client.rendering.world.WorldRegistry;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.backend.RenderBackend;

/**
 * Owns Photonics GPU resources for the lifetime of an Iris pipeline.
 * The native Iris BEGIN composite pass validates compute dispatch and storage-image writes.
 */
public final class PhotonicsRenderer {
    private static final int MAX_LIGHTS = 4096;
    private static final int MAX_LIGHTS_PER_NODE = 16;
    private static final int LIGHT_NODE_SIZE = 8;
    private static final int LIGHT_WORLD_SIZE = 512;
    private static final int BLOCK_TABLE_CAPACITY = 8192;
    private static final int MAX_CHUNK_SECTIONS = 4096;

    private static final RendererLifecycle LIFECYCLE =
        new RendererLifecycle(RenderSystem::isOnRenderThread);

    private static boolean pipelineAttempted;
    private static boolean computeProbeInjected;
    private static boolean computeProbeAttempted;
    private static boolean computeProbePassed;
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
        computeProbeAttempted = false;
        computeProbePassed = false;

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

    /** Called when the ProgramSet mixin has added the native BEGIN-stage compute source. */
    public static void markComputeProbeInjected() {
        computeProbeInjected = true;
    }

    public static void onCompositePassBegin(boolean beginPass) {
        if (!beginPass || LIFECYCLE.state() != RendererLifecycle.State.ACTIVE) {
            return;
        }
        LIFECYCLE.assertRenderThreadAccess();
        if (!computeProbeInjected) {
            Photonics.warn("Iris BEGIN composite pass ran, but the Photonics compute source was not injected.");
            return;
        }
        if (!computeProbeAttempted) {
            computeProbeAttempted = true;
            Photonics.info("Iris BEGIN composite pass entered with the Photonics compute source installed.");
        }
    }

    public static void onCompositePassComplete(boolean beginPass) {
        if (!beginPass
            || !computeProbeInjected
            || !computeProbeAttempted
            || computeProbePassed
            || LIFECYCLE.state() != RendererLifecycle.State.ACTIVE) {
            return;
        }
        LIFECYCLE.assertRenderThreadAccess();
        computeProbePassed = true;
        Photonics.info(
            "Photonics GPU compute probe passed on {}: Iris executed its native BEGIN composite compute shader "
                + "and wrote to a 3D R32_UINT storage image.",
            LIFECYCLE.capabilities().backend()
        );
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
        Photonics.error("Photonics renderer initialization or GPU compute validation failed", failure);
    }

    public static void onPipelineDestroy() {
        LIFECYCLE.assertRenderThreadAccess();
        pipelineAttempted = false;
        computeProbeInjected = false;
        computeProbeAttempted = false;
        computeProbePassed = false;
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

    public static boolean computeProbeInjected() {
        return computeProbeInjected;
    }

    public static boolean computeProbeAttempted() {
        return computeProbeAttempted;
    }

    public static boolean computeProbePassed() {
        return computeProbePassed;
    }
}
