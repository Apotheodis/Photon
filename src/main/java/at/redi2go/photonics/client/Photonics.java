package at.redi2go.photonics.client;

import java.nio.file.Path;
import at.redi2go.photonics.client.config.PhotonicsConfig;
import java.util.Objects;
import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common Photonics bootstrap migrated to Minecraft 26.3 named APIs.
 *
 * Client-only chat delivery is installed by PhotonicsClient. Configuration
 * loading, the renderer, Iris/Sodium hooks, voxel passes, ReSTIR GI, and
 * denoising remain separate migration tasks and are not enabled here.
 */
public final class Photonics implements ModInitializer {
    public static final String MOD_ID = "photonics";
    public static final Path CONFIG_PATH =
        FabricLoader.getInstance().getConfigDir().resolve("photonics.json");
    public static final String DEFAULT_CONFIG_PATH = "assets/photonics/default_config.json";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Version VERSION;
    public static String MOD_VERSION;

    private static volatile Consumer<String> statusMessageHandler =
        message -> LOGGER.info("[{}] {}", MOD_ID, message);

    @Override
    public void onInitialize() {
        ModContainer container = FabricLoader.getInstance()
            .getModContainer(MOD_ID)
            .orElseThrow(() -> new IllegalStateException("Missing Photonics mod container"));

        VERSION = container.getMetadata().getVersion();
        MOD_VERSION = VERSION.getFriendlyString();

        if (!PhotonicsConfig.reloadConfig()) {
            LOGGER.warn("Photonics started with default in-memory configuration; inspect the config error above.");
        }

        LOGGER.info("Initialized Photonics {} bootstrap for Minecraft 26.3.", MOD_VERSION);
    }

    public static void setStatusMessageHandler(Consumer<String> handler) {
        statusMessageHandler = Objects.requireNonNull(handler, "handler");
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
        statusMessageHandler.accept(message);
    }
}
