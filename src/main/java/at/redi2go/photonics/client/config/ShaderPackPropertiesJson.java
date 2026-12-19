package at.redi2go.photonics.client.config;

import java.util.Arrays;
import java.util.Optional;

/** Extracts the JSON payload appended to a Photonics-enabled shaders.properties file. */
public final class ShaderPackPropertiesJson {
    private ShaderPackPropertiesJson() {
    }

    public static Optional<String> extract(String contents) {
        String[] lines = contents.split("\\R", -1);
        for (int index = lines.length - 1; index >= 0; index--) {
            if (lines[index].startsWith("{")) {
                return Optional.of(
                    String.join("\n", Arrays.copyOfRange(lines, index, lines.length))
                        .replace((char) 96, '"')
                );
            }
        }
        return Optional.empty();
    }
}
