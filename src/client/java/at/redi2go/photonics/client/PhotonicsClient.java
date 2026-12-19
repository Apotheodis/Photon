package at.redi2go.photonics.client;

import at.redi2go.photonics.client.config.PhotonicsConfigWatchThread;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Client bootstrap. Only client-safe services are installed here.
 *
 * Iris/Sodium mixins, renderer setup, voxel passes, ReSTIR GI, and denoising
 * remain disabled until their 26.3 APIs are migrated and validated.
 */
public final class PhotonicsClient implements ClientModInitializer {
    private static final Component PREFIX = Component.literal("[")
        .setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY))
        .append(
            Component.literal(Photonics.MOD_ID)
                .setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW))
        )
        .append(
            Component.literal("] ")
                .setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY))
        );

    @Override
    public void onInitializeClient() {
        Photonics.setStatusMessageHandler(PhotonicsClient::sendStatusMessage);
        PhotonicsConfigWatchThread.startWatcher();
        Photonics.LOGGER.warn(
            "Photonics client bootstrap initialized; rendering hooks are not active."
        );
    }

    public static void sendStatusMessage(String message) {
        MutableComponent status = Component.empty()
            .append(PREFIX)
            .append(
                Component.literal(message)
                    .setStyle(Style.EMPTY.withColor(ChatFormatting.WHITE))
            );

        Minecraft.getInstance().gui.chatListener().handleSystemMessage(status, true);
    }
}
