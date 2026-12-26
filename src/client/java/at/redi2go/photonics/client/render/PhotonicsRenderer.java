package at.redi2go.photonics.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.vulkan.VulkanCapabilities;
import at.redi2go.photonics.client.render.vulkan.VulkanContext;
import at.redi2go.photonics.client.render.vulkan.VulkanGpuAllocator;
import at.redi2go.photonics.client.render.vulkan.VulkanVoxelSelfTest;
import at.redi2go.photonics.client.render.vulkan.VulkanTracedLightPass;
import at.redi2go.photonics.client.render.vulkan.VulkanFullscreenComposite;
import at.redi2go.photonics.client.rendering.world.BlockRegistry;
import at.redi2go.photonics.client.rendering.world.LightBinningSettings;
import at.redi2go.photonics.client.rendering.world.LightRegistry;
import at.redi2go.photonics.client.rendering.world.PBlock;
import at.redi2go.photonics.client.rendering.world.PChunk;
import at.redi2go.photonics.client.rendering.world.WorldRegistry;
import net.minecraft.client.Minecraft;

/**
 * Owns Photonics block/light registries while a world is being rendered.
 *
 * <p>On Vulkan everything runs on Minecraft's own device, independent of the
 * shader mod. OpenGL still goes through Iris. No Photonics lighting pass is
 * registered yet.
 */
public final class PhotonicsRenderer {
    private static final int MAX_LIGHTS = 4096;
    private static final int MAX_LIGHTS_PER_NODE = 16;
    private static final int LIGHT_NODE_SIZE = 8;
    private static final int LIGHT_WORLD_SIZE = 512;
    private static final int BLOCK_TABLE_CAPACITY = 8192;
    private static final int MAX_CHUNK_SECTIONS = 8192;

    private static final RendererLifecycle LIFECYCLE =
        new RendererLifecycle(RenderSystem::isOnRenderThread);

    private static boolean pipelineAttempted;
    private static GpuAllocator allocator;
    private static VulkanVoxelSelfTest selfTest;
    private static VulkanTracedLightPass tracedLightPass;
    private static VulkanFullscreenComposite composite;
    private static LightRegistry lightRegistry;
    private static BlockRegistry blockRegistry;
    private static WorldRegistry worldRegistry;

    private PhotonicsRenderer() {
    }

    /** Head of every level render, outside any render pass, whichever shader mod is installed. */
    public static void onLevelRender() {
        boolean vulkan = VulkanContext.deviceOrNull() != null;
        // On OpenGL the Iris pipeline hooks start the renderer instead.
        if (vulkan || !ShaderEngine.installed().hasIris()) onPipelineBegin();
        if (selfTest == null || LIFECYCLE.state() != RendererLifecycle.State.ACTIVE) return;
        try {
            if (Boolean.getBoolean("photonics.smoke")) {
                selfTest.requestSmoke();
                selfTest.runSmokeIfRequested();
            } else {
                selfTest.dispatchWhenReady(worldRegistry);
                if (tracedLightPass != null && selfTest.status() == VulkanVoxelSelfTest.Status.PASSED) {
                    tracedLightPass.dispatch(worldRegistry, lightRegistry);
                }
            }
        } catch (RuntimeException failure) {
            Photonics.error("Photonics GPU work failed; disabling it for this world", failure);
            LIFECYCLE.fail(failure);
            forgetResources();
        }
    }

    /** Tail of every level render, after the world is drawn. Blends the traced light. */
    public static void onLevelRenderComposite() {
        if (composite == null || LIFECYCLE.state() != RendererLifecycle.State.ACTIVE) return;
        if (tracedLightPass == null || tracedLightPass.dispatches() == 0) return;
        try {
            composite.draw();
        } catch (RuntimeException failure) {
            Photonics.error("Photonics composite failed; disabling it for this world", failure);
            composite.close();
            composite = null;
        }
    }

    /** End of every client tick. Releases everything once the player has left the world. */
    public static void onClientTick(Minecraft client) {
        if (Boolean.getBoolean("photonics.smoke")) {
            // The synthetic probe needs no world, so run it as soon as the
            // self-test exists rather than waiting for a level/player to load.
            VulkanVoxelSelfTest st = selfTest;
            if (st != null) {
                st.requestSmoke();
                st.runSmokeIfRequested();
            }
        }
        if (client.level == null) {
            if (pipelineAttempted) onPipelineDestroy();
            return;
        }
        if (worldRegistry != null) worldRegistry.onClientTick(client);
    }

    public static void onPipelineBegin() {
        LIFECYCLE.assertRenderThreadAccess();
        if (pipelineAttempted || LIFECYCLE.state() != RendererLifecycle.State.INACTIVE) {
            return;
        }
        pipelineAttempted = true;

        try {
            boolean vulkan = VulkanContext.deviceOrNull() != null;
            if (!vulkan && !ShaderEngine.installed().hasIris()) {
                throw new IllegalStateException(
                    "Photonics needs Minecraft's Vulkan renderer, or Iris when running on OpenGL"
                );
            }
            RendererLifecycle.Capabilities capabilities = vulkan
                ? VulkanCapabilities.probe()
                : IrisBackendCapabilities.probe(LIFECYCLE);
            long generation = LIFECYCLE.begin(capabilities);
            LIFECYCLE.activate();

            long maxStorageBufferBytes = vulkan
                ? VulkanCapabilities.maxStorageBufferSize()
                : IrisBackendCapabilities.maxStorageBufferSize(LIFECYCLE);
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
            allocator = vulkan
                ? new VulkanGpuAllocator(LIFECYCLE)
                : IrisBackendCapabilities.allocator(LIFECYCLE);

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
            if (vulkan) selfTest = LIFECYCLE.own(new VulkanVoxelSelfTest());
            if (vulkan) tracedLightPass = LIFECYCLE.own(new VulkanTracedLightPass());
            if (vulkan) composite = LIFECYCLE.own(new VulkanFullscreenComposite());

            Photonics.info(
                "{} backend (shader engine: {}) passed Photonics GPU capability checks; registry generation {} is initialized "
                    + "(block table {}, max lights {}, spatial bins enabled, chunk capacity {}, "
                    + "max storage buffer {} bytes). No Photonics lighting pass is active yet.",
                capabilities.backend(),
                ShaderEngine.installed(),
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
            forgetResources();
            Photonics.warn(
                "Photonics registries remain disabled for this world: {}",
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
            forgetResources();
        }
    }

    public static void onClientStopping() {
        onPipelineDestroy();
    }

    public static RendererLifecycle lifecycle() {
        return LIFECYCLE;
    }

    public static GpuAllocator allocator() {
        return allocator;
    }

    /** The GPU voxel check of the current generation, or null outside Vulkan. */
    public static VulkanVoxelSelfTest selfTest() {
        return selfTest;
    }

    private static void forgetResources() {
        allocator = null;
        selfTest = null;
        tracedLightPass = null;
        composite = null;
        lightRegistry = null;
        blockRegistry = null;
        worldRegistry = null;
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
