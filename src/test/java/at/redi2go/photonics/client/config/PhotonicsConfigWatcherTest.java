package at.redi2go.photonics.client.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PhotonicsConfigWatcherTest {
    @TempDir
    Path directory;

    @Test
    void reloadsOnlyWhenTheConfiguredFileChanges() throws Exception {
        Path config = directory.resolve("photonics.json");
        Path unrelated = directory.resolve("other.json");
        Files.writeString(config, "{}");

        CountDownLatch reloaded = new CountDownLatch(1);
        try (PhotonicsConfigWatcher watcher = PhotonicsConfigWatcher.start(config, reloaded::countDown)) {
            Files.writeString(unrelated, "{\"ignored\":true}");
            assertFalse(reloaded.await(350, TimeUnit.MILLISECONDS));

            Files.writeString(config, "{\"updated\":true}");
            assertTrue(reloaded.await(3, TimeUnit.SECONDS));
        }
    }
}
