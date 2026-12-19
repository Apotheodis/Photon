package at.redi2go.photonics.client.test;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.PhotonicsClientDiagnostics;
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
        if (FINISHED.get() || client.level == null || client.player == null) {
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

            if (!FINISHED.compareAndSet(false, true)) return;
            Photonics.info(
                "Client runtime test passed: integrated-server block update reached the client and "
                    + "LevelChunkBlockUpdateMixin ran ({} -> {}).",
                baselineMixinCalls,
                mixinCalls
            );
            client.stop();
            return;
        }

        if (waitTicks > 200) {
            fail(
                client,
                "Timed out waiting for the integrated-server block update at " + targetPosition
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
        client.stop();
        throw new IllegalStateException(message);
    }
}
