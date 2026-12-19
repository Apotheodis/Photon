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
 * Owns Photonics block/light registries for the lifetime of an Iris pipeline.
 * No Photonics render or compute pass is registered yet.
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
                    + "max storage buffer {} bytes). No Photonics render passes are active yet.",
                capabilities.backend(),
                generation,
                blockTableCapacity,
                MAX_LIGHTS,
                chunkSectionCapacity,
                maxStorageBufferBytes
            );
        } catch (RuntimeException | Error failure) {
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
            Photonics.warn(
                "Photonics registries remain disabled for this Iris pipeline: {}",
                failure.getMessage()
            );
        }
    }

    public static void onPipelineDestroy() {
        LIFECYCLE.assertRenderThreadAccess();
        pipelineAttempted = false;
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
}
