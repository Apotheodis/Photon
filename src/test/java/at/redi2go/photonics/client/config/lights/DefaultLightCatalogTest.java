package at.redi2go.photonics.client.config.lights;

import at.redi2go.photonics.client.config.PhotonicsConfig;
import at.redi2go.photonics.client.config.adapter.BlockAdapter;
import at.redi2go.photonics.client.config.lights.block.LightBlock;
import at.redi2go.photonics.client.config.lights.color.LightColor;
import at.redi2go.photonics.client.config.lights.falloff.LightFalloff;
import at.redi2go.photonics.client.config.lights.intensity.LightIntensity;
import at.redi2go.photonics.client.config.lights.radius.LightRadius;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class DefaultLightCatalogTest {
    @Test
    void originalCatalogDeserializesAndBuildsThe26Point3LightList() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        Gson gson = new GsonBuilder()
            .registerTypeAdapter(LightColor.class, new LightColor.Adapter())
            .registerTypeAdapter(LightIntensity.class, new LightIntensity.Adapter())
            .registerTypeAdapter(LightRadius.class, new LightRadius.Adapter())
            .registerTypeAdapter(LightFalloff.class, new LightFalloff.Adapter())
            .registerTypeAdapter(LightBlock.class, new LightBlock.Adapter())
            .registerTypeAdapter(Block.class, new BlockAdapter())
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create();

        try (var stream = getClass().getClassLoader()
            .getResourceAsStream("assets/photonics/default_config.json")) {
            assertNotNull(stream, "Default Photonics light catalog must be packaged");
            PhotonicsConfig config = gson.fromJson(
                new InputStreamReader(stream, StandardCharsets.UTF_8),
                PhotonicsConfig.class
            );
            assertNotNull(config);
            assertEquals(19, config.voxelizedBlocks.size());
            config.defines.setOwner(config);

            LightList lights = new LightList();
            for (LightGroup group : config.lights.values()) {
                group.recordLights(config, lights, config.raytracedLights, 0);
            }
            lights.sort();

            assertFalse(lights.keySet().isEmpty(), "Default light groups must produce block-light entries");
            assertTrue(lights.keySet().size() >= 70,
                "Default catalog should cover the migrated vanilla light-block families");
        }
    }
}
