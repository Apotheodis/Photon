package at.redi2go.photonics.client.config;

import at.redi2go.photonics.client.Photonics;
import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;

/** Client-thread-safe watcher for external edits to config/photonics.json. */
public final class PhotonicsConfigWatchThread extends Thread {
    private static final PhotonicsConfigWatchThread INSTANCE = new PhotonicsConfigWatchThread();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile WatchService service;

    private PhotonicsConfigWatchThread() {
        super("photonics-config-watcher");
        setDaemon(true);
    }

    public static void startWatcher() {
        if (INSTANCE.running.compareAndSet(false, true)) {
            INSTANCE.start();
        }
    }

    public static void stopWatcher() {
        INSTANCE.running.set(false);
        INSTANCE.interrupt();
        WatchService current = INSTANCE.service;
        if (current != null) {
            try {
                current.close();
            } catch (IOException exception) {
                Photonics.warn("Could not close Photonics config watcher", exception);
            }
        }
    }

    @Override
    public void run() {
        Path config = Photonics.CONFIG_PATH;
        Path directory = config.getParent();
        Path filename = config.getFileName();

        try {
            Files.createDirectories(directory);
            service = FileSystems.getDefault().newWatchService();
            directory.register(
                service,
                StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_MODIFY,
                StandardWatchEventKinds.ENTRY_DELETE
            );

            while (running.get()) {
                WatchKey key = service.take();
                boolean changed = false;
                for (WatchEvent<?> event : key.pollEvents()) {
                    if (event.kind() == StandardWatchEventKinds.OVERFLOW) continue;
                    Object context = event.context();
                    if (filename.equals(context)) changed = true;
                }

                if (!key.reset()) {
                    Photonics.warn("Photonics config directory is no longer watchable.");
                    break;
                }

                if (changed && running.get()) {
                    // Atomic file replacement and editor save sequences can emit
                    // several events; coalesce them before scheduling one reload.
                    Thread.sleep(200L);
                    Minecraft.getInstance().execute(() -> {
                        if (!running.get()) return;
                        Photonics.info("Detected external Photonics config change; reloading.");
                        PhotonicsConfig.reloadConfig();
                    });
                }
            }
        } catch (InterruptedException exception) {
            interrupt();
        } catch (ClosedWatchServiceException exception) {
            if (running.get()) Photonics.warn("Photonics config watcher closed unexpectedly", exception);
        } catch (IOException exception) {
            if (running.get()) Photonics.error("Photonics config watcher stopped unexpectedly", exception);
        } finally {
            running.set(false);
            WatchService current = service;
            service = null;
            if (current != null) {
                try {
                    current.close();
                } catch (IOException exception) {
                    Photonics.warn("Could not close Photonics config watcher", exception);
                }
            }
        }
    }
}
