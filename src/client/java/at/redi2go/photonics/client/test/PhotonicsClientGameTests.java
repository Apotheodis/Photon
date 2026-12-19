package at.redi2go.photonics.client.test;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.PhotonicsClientDiagnostics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * Runs inside the real Minecraft client. Exercises loader compatibility,
 * singleplayer chunk loading, and the client LevelChunk block-update Mixin.
 */
@Environment(EnvType.CLIENT)
public final class PhotonicsClientGameTests implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        requireMod("photonics");
        requireMod("iris");
        requireMod("sodium");

        try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            TestServerConnection connection = singleplayer.getConnection();
            connection.waitForChunksDownload();

            long updatesBefore = PhotonicsClientDiagnostics.blockUpdateMixinCalls();
            BlockPos changedPosition = singleplayer.getServer().computeOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                BlockPos position = player.blockPosition().above(2);
                server.getLevel(Level.OVERWORLD).setBlock(
                    position,
                    Blocks.DIAMOND_BLOCK.defaultBlockState(),
                    3
                );
                return position;
            });

            context.waitTick();
            connection.waitForClientboundPackets();

            context.runOnClient(client -> {
                if (client.level == null) {
                    throw new AssertionError("Client level disappeared during block-update test");
                }
                if (!client.level.getBlockState(changedPosition).is(Blocks.DIAMOND_BLOCK)) {
                    throw new AssertionError(
                        "Client did not receive the test block update at " + changedPosition
                    );
                }
            });

            long updatesAfter = PhotonicsClientDiagnostics.blockUpdateMixinCalls();
            if (updatesAfter <= updatesBefore) {
                throw new AssertionError(
                    "LevelChunk block-update Mixin was not invoked; before="
                        + updatesBefore + ", after=" + updatesAfter
                );
            }

            Photonics.info(
                "Client GameTest passed: integrated-server block update reached the client and "
                    + "LevelChunkBlockUpdateMixin ran ({} -> {}).",
                updatesBefore,
                updatesAfter
            );
        }
    }

    private static void requireMod(String modId) {
        if (!FabricLoader.getInstance().isModLoaded(modId)) {
            throw new AssertionError("Required runtime mod was not loaded: " + modId);
        }
    }
}
