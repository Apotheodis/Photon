package at.redi2go.photonics.client.test;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.PhotonicsClientDiagnostics;
import at.redi2go.photonics.client.config.ShaderPackBridge;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import at.redi2go.photonics.client.render.ShaderEngine;
import at.redi2go.photonics.client.render.vulkan.VulkanVoxelSelfTest;
import at.redi2go.photonics.client.rendering.world.LightRegistry;
import at.redi2go.photonics.client.render.RendererLifecycle;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Optional end-to-end runtime probe enabled only by -Dphotonics.runtimeTest=true.
 * It changes a block on the integrated server and verifies the client receives
 * the update through LevelChunk.setBlockState and the Photonics Mixin.
 */
public final class PhotonicsClientRuntimeTest {
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static final AtomicBoolean UPDATE_REQUESTED = new AtomicBoolean();
    private static final AtomicBoolean FINISHED = new AtomicBoolean();

    private static volatile BlockPos targetPosition;
    private static volatile long baselineMixinCalls;
    private static volatile int waitTicks;
    private static volatile int renderWarmupTicks;
    private static volatile boolean blockUpdateVerified;
    private static int packWaitTicks;
    private static int worldWaitTicks;
    private static final java.util.concurrent.atomic.AtomicBoolean probeDumped = new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.util.concurrent.atomic.AtomicBoolean dumped = new java.util.concurrent.atomic.AtomicBoolean(false);

    private PhotonicsClientRuntimeTest() {
    }

    public static void installIfRequested() {
        if (!Boolean.getBoolean("photonics.runtimeTest") || !INSTALLED.compareAndSet(false, true)) {
            return;
        }

        ClientTickEvents.END_CLIENT_TICK.register(PhotonicsClientRuntimeTest::tick);
        Photonics.info("Photonics client runtime probe armed; waiting for a singleplayer world.");
    }

    private static void tick(Minecraft client) {
        if (Boolean.parseBoolean(System.getProperty("photonics.warmOnly"))) {
            if (client.level != null && client.player != null && renderWarmupTicks > 200) System.exit(0);
            return;
        }
        if (FINISHED.get()) {
            if (renderWarmupTicks > 1200) System.exit(3);
            return;
        }
        if (renderWarmupTicks > 900 && !probeDumped.get()) {
            probeDumped.set(true);
            StringBuilder sb = new StringBuilder("Photonics probe watchdog: still not finished after ");
            sb.append(renderWarmupTicks).append(" ticks, dumping all threads:\n");
            for (Thread t : Thread.getAllStackTraces().keySet()) {
                sb.append("  ").append(t.getName()).append(" [").append(t.getState()).append("]\n");
                for (StackTraceElement e : t.getStackTrace()) sb.append("      ").append(e).append('\n');
            }
            Photonics.error(sb.toString(), new IllegalStateException(sb.toString()));
            System.exit(4);
        }
        if (client.level == null || client.player == null) {
            worldWaitTicks++;
            if (worldWaitTicks % 200 == 0) {
                Photonics.info("Waiting for world/player ({} ticks) - a cold shader compile can take a minute", worldWaitTicks);
            }
            if (worldWaitTicks > 3000) {
                fail(client, "World/player never became available after " + worldWaitTicks + " ticks (still on a loading screen?)");
            }
            return;
        }

        if (UPDATE_REQUESTED.compareAndSet(false, true)) {
            targetPosition = findAirPosition(client);
            baselineMixinCalls = PhotonicsClientDiagnostics.blockUpdateMixinCalls();

            MinecraftServer server = client.getSingleplayerServer();
            if (server == null) {
                fail(client, "Headless runtime probe requires an integrated singleplayer server");
                return;
            }

            BlockPos position = targetPosition;
            server.execute(() -> {
                ServerLevel level = server.getLevel(Level.OVERWORLD);
                if (level == null) {
                    throw new IllegalStateException("Integrated server has no overworld");
                }
                level.setBlock(position, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
            });
            Photonics.info("Runtime probe placed a server-side test block at {}.", position);
            return;
        }

        if (blockUpdateVerified) {
            verifyRenderer(client);
            return;
        }

        waitTicks++;
        if (client.level.getBlockState(targetPosition).is(Blocks.DIAMOND_BLOCK)) {
            long mixinCalls = PhotonicsClientDiagnostics.blockUpdateMixinCalls();
            if (mixinCalls <= baselineMixinCalls) {
                fail(
                    client,
                    "Client received the test block but LevelChunkBlockUpdateMixin did not run"
                );
                return;
            }

            blockUpdateVerified = true;
            Photonics.info(
                "Client runtime probe verified the integrated-server block update and "
                    + "LevelChunkBlockUpdateMixin ({} -> {}). Waiting for the renderer.",
                baselineMixinCalls,
                mixinCalls
            );
            verifyRenderer(client);
            return;
        }

        if (waitTicks > 200) {
            fail(
                client,
                "Timed out waiting for the integrated-server block update at " + targetPosition
            );
        }
    }


    private static void verifyRenderer(Minecraft client) {
        renderWarmupTicks++;
        if (renderWarmupTicks % 50 == 0) {
            VulkanVoxelSelfTest selfTest = PhotonicsRenderer.selfTest();
            Photonics.info(
                "Probe status: ticks={}, lifecycle={}, selfTest={}, packEngine={}, maxLights={}",
                renderWarmupTicks,
                PhotonicsRenderer.lifecycle().state(),
                selfTest == null ? "none" : selfTest.status() + " (" + selfTest.detail() + ")",
                ShaderPackBridge.engine(),
                ShaderPackBridge.settings().maxLights()
            );
        }
        RendererLifecycle lifecycle = PhotonicsRenderer.lifecycle();
        RendererLifecycle.State state = lifecycle.state();

        if (state == RendererLifecycle.State.FAILED) {
            Throwable failure = lifecycle.failure();
            fail(
                client,
                "Photonics renderer initialization failed: "
                    + (failure == null ? "unknown failure" : failure.getMessage())
            );
            return;
        }

        if (state == RendererLifecycle.State.ACTIVE) {
            if (PhotonicsRenderer.allocator() == null
                || PhotonicsRenderer.blockRegistry() == null
                || PhotonicsRenderer.lightRegistry() == null
                || PhotonicsRenderer.worldRegistry() == null) {
                fail(client, "Renderer lifecycle is ACTIVE but one or more registries are missing");
                return;
            }

            String expectedEngine = System.getProperty("photonics.expectEngine");
            if (expectedEngine != null && !expectedEngine.equals(ShaderEngine.installed().name())) {
                fail(client, "Expected shader engine " + expectedEngine + " but found " + ShaderEngine.installed());
                return;
            }

            String irisVersion = modVersion("iris");
            if (expectedEngine != null && expectedEngine.equals("IRIS")) {
                if (irisVersion == null) {
                    fail(client, "Iris is installed but its version could not be read");
                    return;
                }
                if (!irisVersion.startsWith("1.12.3")) {
                    fail(client, "Expected Iris 1.12.3+26.3 but found " + irisVersion);
                    return;
                }
            }
            logEngineOnce(irisVersion);

            VulkanVoxelSelfTest selfTest = PhotonicsRenderer.selfTest();
            if (selfTest == null) {
                fail(client, "Renderer is active on " + lifecycle.capabilities().backend() + ", not on Vulkan");
                return;
            }
            if (selfTest.status() == VulkanVoxelSelfTest.Status.FAILED) {
                fail(client, "GPU voxel self-test failed: " + selfTest.detail());
                return;
            }
            String packProblem = packProblem(client);
            if (selfTest.status() == VulkanVoxelSelfTest.Status.PASSED && packProblem == null) {
                if (!FINISHED.compareAndSet(false, true)) return;
                Photonics.info("Photonics probe result: PASS - engine {} backend {} pack {} GPU check {}",
                    ShaderEngine.installed(),
                    lifecycle.capabilities().backend(),
                    ShaderPackBridge.engine() == null ? "none" : ShaderPackBridge.engine(),
                    selfTest.detail());
                System.exit(0);
                Photonics.info(
                    "Client runtime test passed: engine {}, backend {}, pack {}, GPU voxel check {}.",
                    ShaderEngine.installed(),
                    lifecycle.capabilities().backend(),
                    ShaderPackBridge.engine() == null ? "none" : "via " + ShaderPackBridge.engine(),
                    selfTest.detail()
                );
                client.stop();
                return;
            }
            if (renderWarmupTicks > 600) {
                fail(client, "Timed out: GPU self-test " + selfTest.status() + " (" + selfTest.detail()
                    + "), shader pack " + (packProblem == null ? "ok" : packProblem));
            }
            return;
        }

        if (renderWarmupTicks > 100) {
            fail(client, "PhotonicsRenderer did not activate within 100 client ticks (state: " + state + ")");
        }
    }

    /**
     * Checks the pack in ci/shaderpacks/photonics-test, which sets maxLights to
     * 1234 behind a conditional and makes diamond blocks a traced light through
     * block.properties. Returns null when it was read correctly.
     */
    private static String packProblem(Minecraft client) {
        String expected = System.getProperty("photonics.expectPack");
        if (expected == null || expected.isEmpty()) return null;
        if (!expected.equals(ShaderPackBridge.engine())) {
            return "expected from " + expected + " but loaded by " + ShaderPackBridge.engine();
        }
        int maxLights = ShaderPackBridge.settings().maxLights();
        if (maxLights != 1234) return "maxLights is " + maxLights + " instead of 1234";
        LightRegistry lights = PhotonicsRenderer.lightRegistry();
        if (lights == null) return "light registry is missing";
        if (!lights.isTraced(Blocks.DIAMOND_BLOCK.defaultBlockState(), client.level)) {
            return "diamond block is not a traced light";
        }
        // The registry rebuilds its list from block updates, so give it a moment.
        if (lights.totalLights() > 0) {
            packWaitTicks = 0;
            return null;
        }
        packWaitTicks++;
        return packWaitTicks > 600 ? "placed diamond block was not collected" : null;
    }

    /** The installed mod's version string, or null when the mod is absent. */
    private static String modVersion(String modId) {
        var container = FabricLoader.getInstance().getModContainer(modId);
        if (container.isEmpty()) return null;
        return container.get().getMetadata().getVersion().getFriendlyString();
    }

    private static String loggedEngine;

    /** Logs the engine once, not every tick. */
    private static void logEngineOnce(String version) {
        String line = version == null ? ShaderEngine.installed().name()
            : ShaderEngine.installed() + ": " + version;
        if (line.equals(loggedEngine)) return;
        loggedEngine = line;
        Photonics.info("Active shader engine {}.", line);
    }

    private static BlockPos findAirPosition(Minecraft client) {
        BlockPos playerPosition = client.player.blockPosition();
        for (int offset = 3; offset <= 12; offset++) {
            BlockPos candidate = playerPosition.above(offset);
            if (client.level.getBlockState(candidate).isAir()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not find an air block above the test player");
    }

    private static void fail(Minecraft client, String message) {
        if (!FINISHED.compareAndSet(false, true)) return;
        Photonics.error("Photonics probe result: FAIL - " + message, new IllegalStateException(message));
        System.exit(1);
        Photonics.error("Photonics client runtime test failed: " + message, new IllegalStateException(message));
        client.stop();
        throw new IllegalStateException(message);
    }
}
