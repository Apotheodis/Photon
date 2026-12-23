package at.redi2go.photonics.client.config.lights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import at.redi2go.photonics.client.config.PackBlockIds;
import at.redi2go.photonics.client.config.ShaderPackLights;
import at.redi2go.photonics.client.config.lights.LightGroup;
import at.redi2go.photonics.client.config.lights.LightList;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/**
 * Parses the same shader pack CI launches, through a table built from its
 * block.properties entry, so the Photonics JSON and the block lookup cannot
 * drift apart.
 */
final class ShaderPackLightsPackTest {
    private static final Path PACK = Path.of("ci", "shaderpacks", "photonics-test", "shaders");

    @Test
    void readsTheMappedBlockAsATracedLight() throws IOException {
        String contents = Files.readString(PACK.resolve("shaders.properties"), StandardCharsets.UTF_8);
        ShaderPackLights lights = ShaderPackLights.parse(contents, ids(10100, "minecraft:diamond_block"));

        List<LightGroup> groups = lights.groups();
        assertEquals(1, groups.size());
        LightGroup group = groups.get(0);
        assertTrue(group.isTraced, "the ci group must be traced");
        assertTrue(group.blocks != null && !group.blocks.isEmpty(), "the group must name a block");

        LightList list = new LightList();
        lights.registerLights(list);
        assertTrue(list.isTraced(Blocks.DIAMOND_BLOCK), "diamond must be a traced light");
        assertFalse(list.isTraced(Blocks.STONE), "unlisted blocks must stay untraced");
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
