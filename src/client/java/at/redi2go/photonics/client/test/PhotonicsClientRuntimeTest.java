package at.redi2go.photonics.client.test;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.PhotonicsClientDiagnostics;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import at.redi2go.photonics.client.render.RendererLifecycle;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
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
        if (FINISHED.get()) {
            return;
        }
        if (blockUpdateVerified) {
            verifyIrisPipeline(client);
            return;
        }
        if (client.level == null || client.player == null) {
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
                    + "LevelChunkBlockUpdateMixin ({} -> {}). Waiting for Iris pipeline initialization.",
                baselineMixinCalls,
                mixinCalls
            );
            verifyIrisPipeline(client);
            return;
        }

        if (waitTicks > 200) {
            fail(
                client,
                "Timed out waiting for the integrated-server block update at " + targetPosition
            );
        }
    }


    private static void verifyIrisPipeline(Minecraft client) {
        renderWarmupTicks++;
        RendererLifecycle lifecycle = PhotonicsRenderer.lifecycle();
        RendererLifecycle.State state = lifecycle.state();

        if (state == RendererLifecycle.State.FAILED) {
            Throwable failure = lifecycle.failure();
            fail(
                client,
                "Iris pipeline hook ran but Photonics renderer initialization failed: "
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

            if (!PhotonicsRenderer.computeProbePassed()) {
                if (renderWarmupTicks > 80) {
                    fail(client, "Iris compute shader did not compile and dispatch within 80 client ticks "
                        + "(sourceInjected=" + PhotonicsRenderer.computeProbeInjected()
                        + ", beginPassEntered=" + PhotonicsRenderer.computeProbeAttempted()
                        + ", dispatchCompleted=" + PhotonicsRenderer.computeProbePassed() + ")");
                }
                return;
            }

            RendererLifecycle.Capabilities capabilities = lifecycle.capabilities();
            if (!FINISHED.compareAndSet(false, true)) return;
            Photonics.info(
                "Client runtime test passed: block update Mixin ran and Iris {} pipeline initialized "
                    + "Photonics block/light/world registries (generation {}), and the native BEGIN compute probe "
                    + "compiled and dispatched successfully. Storage-image writes are not yet validated.",
                capabilities == null ? "unknown" : capabilities.backend(),
                lifecycle.generation()
            );
            return;
        }

        if (renderWarmupTicks > 20) {
            fail(
                client,
                "Iris pipeline did not activate PhotonicsRenderer within 20 rendered client ticks "
                    + "(lifecycle state: " + state + ")"
            );
        }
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
        Photonics.error("Photonics client runtime test failed: " + message, new IllegalStateException(message));
        // Let the headless runtime harness finish its configured tick window; CI evaluates this log marker.
    }
}
