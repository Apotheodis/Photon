package at.redi2go.photonics.client.config;

import at.redi2go.photonics.client.config.lights.LightDefines;
import at.redi2go.photonics.client.config.lights.LightGroup;
import at.redi2go.photonics.client.config.lights.LightList;
import at.redi2go.photonics.client.config.lights.LightsProvider;
import at.redi2go.photonics.client.config.lights.block.LightBlock;
import at.redi2go.photonics.client.config.lights.predicate.LightPredicate;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.properties.Property;

/** Resolves a shader pack's block.properties numbers into Photonics light groups. */
public final class ShaderPackLights implements LightsProvider, Variable.Owner {
    LightDefines defines = LightDefines.EMPTY;
    LinkedHashMap<String, LightGroup> lights = new LinkedHashMap<>();
    private transient PackBlockIds blockIds;
    private transient Set<Block> usedBlocks;
    private transient int revision;

    public void setBlockIds(PackBlockIds ids) {
        blockIds = Objects.requireNonNull(ids, "ids");
        usedBlocks = null;
        if (defines == null) defines = new LightDefines();
        if (lights == null) lights = new LinkedHashMap<>();
        revision++;
        defines.setOwner(this);
    }

    private void loadUsedBlocks() {
        if (usedBlocks != null) return;
        usedBlocks = new HashSet<>();
        for (PackBlockIds.Entry entry : blockIds.all()) {
            if (!entry.tag()) lookup(entry.name()).ifPresent(usedBlocks::add);
        }
    }

    /** The groups the pack declared, in file order. */
    public List<LightGroup> groups() {
        return List.copyOf(lights.values());
    }

    @Override
    public void registerLights(LightList destination) {
        for (LightGroup group : lights.values()) {
            group.recordLights(this, destination, PhotonicsConfig.getTracedOverrides(), 1000);
        }
    }

    @Override public void registerChangeListener(Runnable listener) { }
    @Override public void clearListeners() { }
    @Override public int mod() { return revision; }

    @Override
    public <T> Optional<T> getValue(Variable.Type<T> type, String name) {
        if (type == LightBlock.TYPE) {
            try {
                int id = Integer.parseInt(name);
                List<PackBlockIds.Entry> entries = blockIds.entries(id);
                if (entries.isEmpty()) return Optional.empty();
                return Optional.of(cast(new ShaderLightBlock(entries)));
            } catch (NumberFormatException exception) {
                return Optional.empty();
            }
        }
        return defines.getValue(type, name);
    }

    private static <T> T cast(Object value) {
        @SuppressWarnings("unchecked") T result = (T) value;
        return result;
    }

    public static ShaderPackLights parse(String contents, PackBlockIds ids) {
        String json = ShaderPackPropertiesJson.extract(contents).orElse(null);
        ShaderPackLights parsed = json == null
            ? new ShaderPackLights()
            : PhotonicsConfig.fromJson(json, ShaderPackLights.class);
        if (parsed == null) parsed = new ShaderPackLights();
        parsed.setBlockIds(ids);
        return parsed;
    }

    private static Optional<Block> lookup(String name) {
        // Packs list blocks of mods that are not installed; the registry would answer those with air.
        return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(name));
    }

    private final class ShaderLightBlock implements LightBlock {
        private final List<PackBlockIds.Entry> entries;

        private ShaderLightBlock(List<PackBlockIds.Entry> entries) {
            this.entries = entries;
        }

        @Override
        public List<LightPredicate> listPredicates() throws CommandSyntaxException {
            loadUsedBlocks();
            LinkedHashMap<String, LightPredicate> result = new LinkedHashMap<>();
            for (PackBlockIds.Entry entry : entries) {
                if (entry.tag()) {
                    TagKey<Block> key = TagKey.create(Registries.BLOCK, Identifier.parse(entry.name()));
                    for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(key)) {
                        put(result, holder.value(), entry.properties());
                    }
                    continue;
                }
                lookup(entry.name()).ifPresent(block -> put(result, block, entry.properties()));
            }
            return List.copyOf(result.values());
        }

        /** A block listed twice with the same properties is one light, not two. */
        private static void put(
            LinkedHashMap<String, LightPredicate> result, Block block, Map<String, String> properties
        ) {
            String key = block.toString() + '\u0000' + properties;
            result.putIfAbsent(key, new ShaderPredicate(block, properties));
        }
    }

    private record ShaderPredicate(Block block, Map<String, String> vagueProperties) implements LightPredicate {
        private ShaderPredicate {
            Objects.requireNonNull(block, "block");
            Objects.requireNonNull(vagueProperties, "vagueProperties");
        }

        @Override public int priority() { return 0; }

        @Override
        public boolean test(BlockInWorld inWorld) {
            BlockState state = inWorld.getState();
            if (!state.is(block)) return false;

            for (Map.Entry<String, String> entry : vagueProperties.entrySet()) {
                Property<?> property = block.getStateDefinition().getProperty(entry.getKey());
                if (property == null) return false;
                Comparable<?> expected = property.getValue(entry.getValue()).orElse(null);
                if (expected == null || !expected.equals(state.getValue(property))) return false;
            }
            return true;
        }
    }
}
