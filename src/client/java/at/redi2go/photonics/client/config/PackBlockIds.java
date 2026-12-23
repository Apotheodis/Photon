package at.redi2go.photonics.client.config;

import java.util.List;
import java.util.Map;

/** A shader pack's block.properties table, independent of the engine that parsed it. */
public interface PackBlockIds {
    /** What the pack lists under one number, blocks before tags. Empty when it lists nothing. */
    List<Entry> entries(int id);

    List<Entry> all();

    /** @param name namespaced block or tag name */
    record Entry(boolean tag, String name, Map<String, String> properties) {
        public Entry {
            properties = Map.copyOf(properties);
        }
    }
}
