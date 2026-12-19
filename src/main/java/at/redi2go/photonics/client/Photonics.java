package at.redi2go.photonics.client;

import java.nio.file.Path;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common Photonics bootstrap migrated to Minecraft 26.3 named APIs.
 *
 * Configuration loading, the client renderer, Iris/Sodium hooks, voxel passes,
 * ReSTIR GI, and denoising remain separate migration tasks and are not enabled
 * by this entrypoint.
 */
public final class Photonics implements ModInitializer {
    public static final String MOD_ID = "photonics";
    public static final Path CONFIG_PATH =
        FabricLoader.getInstance().getConfigDir().resolve("photonics.json");
    public static final String DEFAULT_CONFIG_PATH = "assets/photonics/default_config.json";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Version VERSION;
    public static String MOD_VERSION;

    private static final Component PREFIX = Component.literal("[")
        .setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY))
        .append(
            Component.literal(MOD_ID)
                .setStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW))
        )
        .append(
            Component.literal("] ")
                .setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY))
        );

    @Override
    public void onInitialize() {
        ModContainer container = FabricLoader.getInstance()
            .getModContainer(MOD_ID)
            .orElseThrow(() -> new IllegalStateException("Missing Photonics mod container"));

        VERSION = container.getMetadata().getVersion();
        MOD_VERSION = VERSION.getFriendlyString();

        LOGGER.info("Initialized Photonics {} bootstrap for Minecraft 26.3.", MOD_VERSION);
    }

    public static void info(String message, Object... arguments) {
        LOGGER.info(message, arguments);
    }

    public static void warn(String message, Object... arguments) {
        LOGGER.warn(message, arguments);
    }

    public static void error(Exception exception) {
        LOGGER.error("Photonics reported an error:", exception);
    }

    public static void error(String message, Throwable exception) {
        LOGGER.error(message, exception);
    }

    public static void sendStatusMessage(String message) {
        MutableComponent status = Component.empty()
            .append(PREFIX)
            .append(
                Component.literal(message)
                    .setStyle(Style.EMPTY.withColor(ChatFormatting.WHITE))
            );

        Minecraft.getInstance().gui
            .chatListener()
            .handleSystemMessage(status, true);
    }
}
