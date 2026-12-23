package at.redi2go.photonics.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Guards the metadata that decides which engines and mixins the build accepts. */
final class ModMetadataTest {
    private static final Path MIXIN_DIR = Path.of("src/main/resources");
    private static final Path SOURCE_MIXIN_DIR = Path.of("src/client/java/at/redi2go/photonics/client/mixin");

    @SuppressWarnings("unchecked")
    private static Map<String, Object> json(String resource) throws Exception {
        try (InputStream stream = ModMetadataTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(stream, "missing resource " + resource);
            return new com.google.gson.Gson().fromJson(new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                Map.class);
        }
    }

    @Test
    void irisIsOptionalAndPinnedTo1123() throws Exception {
        Map<String, Object> mod = json("fabric.mod.json");
        Map<String, Object> depends = asMap(mod.get("depends"));
        assertFalse(depends.containsKey("iris"), "Iris must stay optional for the vanilla leg");
        assertFalse(depends.containsKey("sodium"), "Sodium must stay optional");

        Map<String, Object> suggests = asMap(mod.get("suggests"));
        Map<String, Object> breaks = asMap(mod.get("breaks"));
        assertTrue(suggests.get("iris").toString().startsWith(">=1.12.3"),
            "Iris target must be 1.12.3+, was " + suggests.get("iris"));
        assertTrue(breaks.get("iris").toString().startsWith("<1.12.3"),
            "Iris floor must be 1.12.3, was " + breaks.get("iris"));
    }

    @Test
    void everyDeclaredMixinHasAStub() throws Exception {
        Map<String, Object> config = json("photonics.client.mixins.json");
        List<String> clients = (List<String>) config.get("client");
        assertFalse(clients.isEmpty(), "the mixin list must not be empty");
        for (String name : clients) {
            Path source = SOURCE_MIXIN_DIR.resolve(name + ".java");
            assertTrue(Files.isRegularFile(source), "declared mixin has no source: " + name);
        }
        assertNotNull(config.get("plugin"), "the mixin plugin must be declared so optional engines stay optional");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : Map.of();
    }
}
