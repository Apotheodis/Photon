package at.redi2go.photonics.client.config;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Watches the parent directory so atomic config-file replacements are observed.
 * Reload callbacks run on this daemon thread; callers must dispatch to the
 * Minecraft client thread before touching client-owned state.
 */
public final class PhotonicsConfigWatcher implements AutoCloseable {
    private static final long QUIET_PERIOD_MILLIS = 200L;

    private final Path fileName;
    private final WatchService watchService;
    private final Runnable reload;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Thread worker;

    private PhotonicsConfigWatcher(Path fileName, WatchService watchService, Runnable reload) {
        this.fileName = fileName;
        this.watchService = watchService;
        this.reload = reload;
        this.worker = new Thread(this::watchLoop, "Photonics config watcher");
        this.worker.setDaemon(true);
    }

    public static PhotonicsConfigWatcher start(Path configFile, Runnable reload) throws IOException {
        Objects.requireNonNull(configFile, "configFile");
        Objects.requireNonNull(reload, "reload");

        Path absolute = configFile.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        Path name = absolute.getFileName();
        if (parent == null || name == null) {
            throw new IllegalArgumentException("Config file must have a parent directory and file name");
        }

        Files.createDirectories(parent);
        WatchService service = FileSystems.getDefault().newWatchService();
        try {
            parent.register(
                service,
                StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_MODIFY,
                StandardWatchEventKinds.ENTRY_DELETE
            );
            PhotonicsConfigWatcher watcher = new PhotonicsConfigWatcher(name, service, reload);
            watcher.worker.start();
            return watcher;
        } catch (RuntimeException exception) {
            try {
                service.close();
            } catch (IOException ignored) {
                // Preserve the registration failure.
            }
            throw exception;
        }
    }

    private void watchLoop() {
        try {
            while (running.get()) {
                WatchKey key = watchService.take();
                boolean changed = consume(key);

                while (running.get()) {
                    WatchKey pending = watchService.poll(QUIET_PERIOD_MILLIS, TimeUnit.MILLISECONDS);
                    if (pending == null) break;
                    changed |= consume(pending);
                }

                if (changed && running.get()) reload.run();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (java.nio.file.ClosedWatchServiceException ignored) {
            // Normal shutdown.
        } catch (RuntimeException exception) {
            if (running.get()) throw exception;
        }
    }

    private boolean consume(WatchKey key) {
        boolean changed = false;
        for (WatchEvent<?> event : key.pollEvents()) {
            if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                changed = true;
                continue;
            }
            Object context = event.context();
            if (fileName.equals(context)) changed = true;
        }
        if (!key.reset()) running.set(false);
        return changed;
    }

    @Override
    public void close() {
        if (running.getAndSet(false)) {
            try {
                watchService.close();
            } catch (IOException ignored) {
                // Shutdown is best-effort; the daemon worker cannot keep the client alive.
            }
            worker.interrupt();
        }
    }
}
