package at.redi2go.photonics.client.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import at.redi2go.photonics.client.api.PhotonicsShaderSettings;
import at.redi2go.photonics.client.config.lights.LightList;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class ShaderPackBridgeTest {
    private static final Path PACK = Path.of("ci", "shaderpacks", "photonics-test", "shaders");

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        ShaderPackBridge.clear();
    }

    @Test
    void loadsThePackThroughTheEngineAgnosticBridge() throws IOException {
        String contents = Files.readString(PACK.resolve("shaders.properties"), StandardCharsets.UTF_8);
        PhotonicsShaderSettings settings = PhotonicsShaderSettings.parse("photonics.maxLights=1234", warning -> { });

        ShaderPackBridge.load("Iris", contents, settings, ids(10100, "minecraft:diamond_block"));

        assertEquals("Iris", ShaderPackBridge.engine());
        assertEquals(1234, ShaderPackBridge.settings().maxLights());
        assertNotNull(PhotonicsConfig.getShaderPackProvider());

        LightList list = new LightList();
        PhotonicsConfig.getShaderPackProvider().registerLights(list);
        assertTrue(list.isTraced(Blocks.DIAMOND_BLOCK), "the pack's block must be traced");
        assertFalse(list.isTraced(Blocks.STONE), "unlisted blocks must stay untraced");
        assertTrue(PhotonicsConfig.getShaderPackProvider() instanceof ShaderPackLights,
            "the bridge must install the parsed pack provider");
    }

    @Test
    void clearRemovesTheProviderAndRestoresDefaults() {
        ShaderPackBridge.load("Vitrail", "photonics.enabled=true",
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
