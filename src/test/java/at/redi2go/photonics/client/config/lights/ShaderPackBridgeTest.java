package at.redi2go.photonics.client.config.lights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import at.redi2go.photonics.client.api.PhotonicsShaderSettings;
import at.redi2go.photonics.client.config.PackBlockIds;
import at.redi2go.photonics.client.config.ShaderPackBridge;
import at.redi2go.photonics.client.config.ShaderPackLights;
import at.redi2go.photonics.client.config.PhotonicsConfig;
import at.redi2go.photonics.client.config.lights.LightGroup;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Bridge wiring only: no Minecraft bootstrap. Registry and light behaviour is
 * covered by ShaderPackLightsPackTest, which bootstraps and runs the real path.
 */
final class ShaderPackBridgeTest {
    private static final Path PACK = Path.of("ci", "shaderpacks", "photonics-test", "shaders");

    @AfterEach
    void reset() {
        ShaderPackBridge.clear();
    }

    @Test
    void loadsThePackAndInstallsItsProvider() throws IOException {
        String contents = Files.readString(PACK.resolve("shaders.properties"), StandardCharsets.UTF_8);
        PhotonicsShaderSettings settings = PhotonicsShaderSettings.parse(
            "photonics.maxLights=1234", warning -> { });

        ShaderPackBridge.load("Iris", contents, settings, ids(10100, "minecraft:diamond_block"));

        assertEquals("Iris", ShaderPackBridge.engine());
        assertEquals(1234, ShaderPackBridge.settings().maxLights());
        assertNotNull(PhotonicsConfig.getShaderPackProvider());
        assertTrue(PhotonicsConfig.getShaderPackProvider() instanceof ShaderPackLights);
        List<LightGroup> groups = ((ShaderPackLights) PhotonicsConfig.getShaderPackProvider()).groups();
        assertEquals(1, groups.size(), "the pack declares one light group");
        assertEquals(1, groups.get(0).blocks.size(), "the group must resolve its block");
    }

    @Test
    void clearRemovesTheProviderAndRestoresDefaults() throws IOException {
        String contents = Files.readString(PACK.resolve("shaders.properties"), StandardCharsets.UTF_8);
        ShaderPackBridge.load("Vitrail", contents,
            PhotonicsShaderSettings.parse("photonics.maxLights=7", warning -> { }),
            ids(1, "minecraft:stone"));

        assertNotNull(PhotonicsConfig.getShaderPackProvider());

        ShaderPackBridge.clear();

        assertNull(ShaderPackBridge.engine());
        assertNull(PhotonicsConfig.getShaderPackProvider());
        assertEquals(PhotonicsShaderSettings.defaults(), ShaderPackBridge.settings());
    }

    private static PackBlockIds ids(int id, String blockName) {
        Map<Integer, List<PackBlockIds.Entry>> table = new LinkedHashMap<>();
        table.put(id, List.of(new PackBlockIds.Entry(false, blockName, Map.of())));
        return new PackBlockIds() {
            @Override public List<Entry> entries(int key) { return table.getOrDefault(key, List.of()); }
            @Override public List<Entry> all() { return table.values().stream().flatMap(List::stream).toList(); }
        };
    }
}
