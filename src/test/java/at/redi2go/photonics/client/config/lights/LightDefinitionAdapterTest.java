package at.redi2go.photonics.client.config.lights;

import at.redi2go.photonics.client.config.Variable;
import at.redi2go.photonics.client.config.lights.block.LightBlock;
import at.redi2go.photonics.client.config.lights.color.LightColor;
import at.redi2go.photonics.client.config.lights.falloff.LightFalloff;
import at.redi2go.photonics.client.config.lights.intensity.LightIntensity;
import at.redi2go.photonics.client.config.lights.radius.LightRadius;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.FieldNamingPolicy;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class LightDefinitionAdapterTest {
    private static Gson gson() {
        return new GsonBuilder()
            .registerTypeAdapter(LightColor.class, new LightColor.Adapter())
            .registerTypeAdapter(LightIntensity.class, new LightIntensity.Adapter())
            .registerTypeAdapter(LightRadius.class, new LightRadius.Adapter())
            .registerTypeAdapter(LightFalloff.class, new LightFalloff.Adapter())
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create();
    }

    @Test
    void resolvesNamedColorAndNumericDefinitions() {
        String json = """
            {
              "colors": {"base": "#123456", "alias": "*base"},
              "intensities": {"base": 2.5, "alias": "*base"},
              "radii": {"base": 4.0, "alias": "*base"},
              "falloffs": {"base": 0.75, "alias": "*base"}
            }
            """;
        LightDefines definitions = gson().fromJson(json, LightDefines.class);
        Variable.Owner owner = new Variable.Owner() {
            @Override public int mod() { return 1; }
            @Override public <T> Optional<T> getValue(Variable.Type<T> type, String name) {
                return definitions.getValue(type, name);
            }
        };
        definitions.setOwner(owner);

        LightColor color = definitions.getValue(LightColor.TYPE, "alias").orElseThrow();
        assertEquals(0x12, color.red());
        assertEquals(0x34, color.green());
        assertEquals(0x56, color.blue());
        assertEquals(2.5F, definitions.getValue(LightIntensity.TYPE, "alias").orElseThrow().get());
        assertEquals(4.0F, definitions.getValue(LightRadius.TYPE, "alias").orElseThrow().get());
        assertEquals(0.75F, definitions.getValue(LightFalloff.TYPE, "alias").orElseThrow().get());
    }

    @Test
    void parsesAndFormatsRgbColors() throws Exception {
        LightColor color = new LightColor.Adapter()
            .read(new com.google.gson.stream.JsonReader(new java.io.StringReader("\"rgb(1, 0.5, 0)\"")));
        assertEquals("#ff7f00", color.toHex());
        assertEquals(0xFF7F00, color.toOpaque());
    }

    @Test
    void parsesLightBlockSelectorsAndPriorityOverrides() throws Exception {
        LightBlock.Adapter adapter = new LightBlock.Adapter();
        LightBlock plain = adapter.read(new com.google.gson.stream.JsonReader(
            new java.io.StringReader("\"minecraft:torch\"")
        ));
        assertInstanceOf(at.redi2go.photonics.client.config.lights.block.DefaultLightBlock.class, plain);

        LightBlock prioritized = adapter.read(new com.google.gson.stream.JsonReader(
            new java.io.StringReader("{\"priority\":7,\"value\":\"minecraft:lantern\"}")
        ));
        assertInstanceOf(at.redi2go.photonics.client.config.lights.block.LightBlockWithPriority.class, prioritized);
        assertEquals(7,
            ((at.redi2go.photonics.client.config.lights.block.LightBlockWithPriority) prioritized).priority());

        LightBlock variable = adapter.read(new com.google.gson.stream.JsonReader(
            new java.io.StringReader("\"*torch_group\"")
        ));
        assertInstanceOf(at.redi2go.photonics.client.config.lights.block.LightBlockVariable.class, variable);
    }

    @Test
    void packagesTheOriginalPhotonicsLightCatalog() throws Exception {
        try (java.io.InputStream input = getClass().getClassLoader()
            .getResourceAsStream("assets/photonics/default_config.json")) {
            assertNotNull(input, "default Photonics config resource must be packaged");
            com.google.gson.JsonObject root = com.google.gson.JsonParser
                .parseReader(new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject();
            assertTrue(root.getAsJsonObject("defines").getAsJsonObject("colors").size() >= 20);
            assertTrue(root.getAsJsonObject("lights").getAsJsonObject("minecraft").getAsJsonObject("overrides").size() >= 10);
            assertTrue(root.getAsJsonArray("voxelized_blocks").size() >= 10);
        }
    }

    @Test
    void rejectsUnknownNamedDefinitions() {
        LightDefines definitions = new LightDefines();
        Variable.Owner owner = new Variable.Owner() {
            @Override public int mod() { return 1; }
            @Override public <T> Optional<T> getValue(Variable.Type<T> type, String name) {
                return definitions.getValue(type, name);
            }
        };
        definitions.setOwner(owner);
        LightColor unresolved;
        try {
            unresolved = new LightColor.Adapter().read(
                new com.google.gson.stream.JsonReader(new java.io.StringReader("\"*missing\""))
            );
        } catch (java.io.IOException exception) {
            throw new AssertionError(exception);
        }
        ((Variable<?>) unresolved).setOwner(owner);
        assertThrows(IllegalArgumentException.class, unresolved::red);
    }
}
