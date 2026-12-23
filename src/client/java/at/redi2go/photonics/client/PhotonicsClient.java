package at.redi2go.photonics.client;

import at.redi2go.photonics.client.config.PhotonicsConfig;
import at.redi2go.photonics.client.config.PhotonicsConfigWatcher;
import at.redi2go.photonics.client.mixin.DebugScreenOverlayAccessor;
import at.redi2go.photonics.client.render.PhotonicsRenderer;
import at.redi2go.photonics.client.test.PhotonicsClientRuntimeTest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import at.redi2go.photonics.client.render.ShaderEngine;
import at.redi2go.photonics.client.rendering.world.WorldRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.debugchart.LocalSampleLogger;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Client bootstrap: configuration watching, world data events, and the debug
 * entry. The lighting passes (ReSTIR GI, denoising) are not ported yet.
 */
public final class PhotonicsClient implements ClientModInitializer {
    private static final Identifier FRAME_TIME_ENTRY =
        Identifier.fromNamespaceAndPath(Photonics.MOD_ID, "frame_time");
    private static final Identifier DEBUG_GROUP =
        Identifier.fromNamespaceAndPath(Photonics.MOD_ID, "main");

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
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            stopConfigWatcher();
            PhotonicsRenderer.onClientStopping();
        });
        WorldRegistry.installEventForwarding(PhotonicsRenderer::worldRegistry);
        ClientTickEvents.END_CLIENT_TICK.register(PhotonicsRenderer::onClientTick);
        registerFrameTimeDebugEntry();
        if (ShaderEngine.installed() == ShaderEngine.IRIS_AND_VITRAIL) {
            Photonics.warn(
                "Iris and Vitrail are both installed. Iris 1.12+ and Vitrail each draw shader packs on Vulkan, "
                    + "so remove one of them."
            );
        }
        PhotonicsClientRuntimeTest.installIfRequested();
        Photonics.LOGGER.warn(
            "Photonics client initialized (shader engine: {}). Voxel and light data are active; "
                + "the lighting passes are not ported yet.",
            ShaderEngine.installed()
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

    private static void registerFrameTimeDebugEntry() {
        DebugScreenEntries.register(FRAME_TIME_ENTRY, new DebugScreenEntry() {
            @Override
            public void display(
                DebugScreenDisplayer displayer,
                @Nullable Level level,
                @Nullable LevelChunk levelChunk,
                @Nullable LevelChunk levelChunk2
            ) {
                LocalSampleLogger tracker =
                    ((DebugScreenOverlayAccessor) Minecraft.getInstance().getDebugOverlay())
                        .photonics$getFrameTimeLogger();
                int size = tracker.size();
                if (size == 0) {
                    displayer.addToGroup(DEBUG_GROUP, List.of("Frame time samples: unavailable"));
                    return;
                }

                int firstSample = Math.max(0, size - 30);
                double total = 0.0;
                double min = Double.MAX_VALUE;
                double max = 0.0;
                for (int i = firstSample; i < size; i++) {
                    double sample = tracker.get(i);
                    total += sample;
                    min = Math.min(min, sample);
                    max = Math.max(max, sample);
                }

                double lastFrameMillis = tracker.get(size - 1) / 1_000_000.0;
                double averageMillis = total / (size - firstSample) / 1_000_000.0;
                double minMillis = min / 1_000_000.0;
                double maxMillis = max / 1_000_000.0;

                List<String> lines = new ArrayList<>(4);
                lines.add(String.format("Frame time (last frame) - %.2fms", lastFrameMillis));
                lines.add(String.format("Frame time (average) - %.2fms", averageMillis));
                lines.add(String.format("Frame time (min) - %.2fms", minMillis));
                lines.add(String.format("Frame time (max) - %.2fms", maxMillis));
                displayer.addToGroup(DEBUG_GROUP, lines);
            }
        });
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
