package at.redi2go.photonics.client.config;

import java.util.ArrayList;
import java.util.List;
import net.irisshaders.iris.shaderpack.IdMap;

/** Reads Iris' block.properties table. */
public record IrisPackBlockIds(IdMap map) implements PackBlockIds {
    @Override
    public List<Entry> entries(int id) {
        List<Entry> result = new ArrayList<>();
        var blocks = map.getBlockProperties().get(id);
        if (blocks != null) {
            blocks.forEach(entry -> result.add(new Entry(false, entry.id().toString(), entry.propertyPredicates())));
        }
        var tags = map.getTagEntries().get(id);
        if (tags != null) {
            tags.forEach(entry -> result.add(new Entry(true, entry.id().toString(), entry.propertyPredicates())));
        }
        return result;
    }

    @Override
    public List<Entry> all() {
        List<Entry> result = new ArrayList<>();
        for (int id : map.getBlockProperties().keySet()) result.addAll(entries(id));
        return result;
    }
}
