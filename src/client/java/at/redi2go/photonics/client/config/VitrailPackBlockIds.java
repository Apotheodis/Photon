package at.redi2go.photonics.client.config;

import dev.vitrail.pack.id.BlockIds;
import java.util.Comparator;
import java.util.List;

/** Reads Vitrail's block.properties table. */
public record VitrailPackBlockIds(BlockIds ids) implements PackBlockIds {
    @Override
    public List<Entry> entries(int id) {
        return ids.entries().stream()
            .filter(entry -> entry.id() == id)
            .sorted(Comparator.comparing(BlockIds.Entry::tag))
            .map(VitrailPackBlockIds::convert)
            .toList();
    }

    @Override
    public List<Entry> all() {
        return ids.entries().stream().map(VitrailPackBlockIds::convert).toList();
    }

    private static Entry convert(BlockIds.Entry entry) {
        return new Entry(entry.tag(), entry.name(), entry.predicates());
    }
}
