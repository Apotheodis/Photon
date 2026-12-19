package at.redi2go.photonics.client;

import at.redi2go.photonics.client.config.PhotonicsConfig;
import at.redi2go.photonics.client.config.PhotonicsConfigWatcher;
import java.io.IOException;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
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

    private static volatile PhotonicsConfigWatcher configWatcher;

    @Override
    public void onInitializeClient() {
        Photonics.setStatusMessageHandler(PhotonicsClient::sendStatusMessage);
        startConfigWatcher();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> stopConfigWatcher());
        Photonics.LOGGER.warn(
            "Photonics client bootstrap initialized; rendering hooks are not active."
        );
    }

    private static void startConfigWatcher() {
        try {
            configWatcher = PhotonicsConfigWatcher.start(
                Photonics.CONFIG_PATH,
                () -> Minecraft.getInstance().execute(PhotonicsConfig::reloadConfig)
            );
        } catch (IOException exception) {
            Photonics.error("Could not start Photonics configuration watcher", exception);
        }
    }

    private static void stopConfigWatcher() {
        PhotonicsConfigWatcher watcher = configWatcher;
        configWatcher = null;
        if (watcher != null) watcher.close();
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
