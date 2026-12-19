package at.redi2go.photonics.client.config;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class ShaderPackPropertiesJsonTest {
    @Test
    void extractsTrailingJsonPayload() {
        String contents = """
            # ordinary shader properties
            profile.LOW = 0
            {
              "defines": {
                "colors": {
                  "torch": "#ffaa55"
                }
              }
            }
            """;
        String json = ShaderPackPropertiesJson.extract(contents).orElseThrow();
        assertTrue(json.startsWith("{"));
        assertTrue(json.contains("\"defines\""));
        assertTrue(json.contains("\"#ffaa55\""));
    }

    @Test
    void returnsEmptyWhenNoJsonPayloadExists() {
        assertTrue(ShaderPackPropertiesJson.extract("profile.LOW = 0\n# no Photonics data").isEmpty());
    }
}
