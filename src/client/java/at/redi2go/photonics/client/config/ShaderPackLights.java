package at.redi2go.photonics.client.config;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.config.lights.LightDefines;
import at.redi2go.photonics.client.config.lights.LightGroup;
import at.redi2go.photonics.client.config.lights.LightList;
import at.redi2go.photonics.client.config.lights.LightsProvider;
import at.redi2go.photonics.client.config.lights.block.LightBlock;
import at.redi2go.photonics.client.config.lights.predicate.LightPredicate;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.irisshaders.iris.shaderpack.IdMap;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.materialmap.BlockEntry;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.materialmap.TagEntry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.properties.Property;

/** Bridges Iris's block.properties ID map into Photonics light groups. */
public final class ShaderPackLights implements LightsProvider, Variable.Owner {
    LightDefines defines = LightDefines.EMPTY;
    LinkedHashMap<String, LightGroup> lights = new LinkedHashMap<>();
    private ShaderPack shaderPack;
    private Set<Block> usedBlocks;
    private int revision;

    public void setShaderPack(ShaderPack pack) {
        shaderPack = Objects.requireNonNull(pack, "pack");
        revision++;
        defines.setOwner(this);
    }

    private void loadUsedBlocks() {
        if (usedBlocks != null) return;
        usedBlocks = new HashSet<>();
        IdMap idMap = shaderPack.getIdMap();
        for (List<BlockEntry> entries : idMap.getBlockProperties().values()) {
            for (BlockEntry entry : entries) {
                lookup(entry.id()).ifPresent(usedBlocks::add);
            }
        }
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
                IdMap idMap = shaderPack.getIdMap();
                List<BlockEntry> blocks = idMap.getBlockProperties().get(id);
                List<TagEntry> tags = idMap.getTagEntries().get(id);
                if (blocks == null && tags == null) return Optional.empty();
                return Optional.of(cast(new ShaderLightBlock(blocks, tags)));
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

    public static ShaderPackLights parse(String contents, ShaderPack pack) {
        String[] lines = contents.split("\\R", -1);
        int start = -1;
        for (int index = lines.length - 1; index >= 0; index--) {
            if (lines[index].startsWith("{")) {
                start = index;
                break;
            }
        }

        ShaderPackLights parsed;
        if (start < 0) {
            parsed = new ShaderPackLights();
        } else {
            String json = String.join("\n", Arrays.copyOfRange(lines, start, lines.length)).replace('`', '"');
            parsed = PhotonicsConfig.fromJson(json, ShaderPackLights.class);
            if (parsed == null) parsed = new ShaderPackLights();
        }
        parsed.setShaderPack(pack);
        return parsed;
    }

    private static Optional<Block> lookup(NamespacedId id) {
        Identifier identifier = Identifier.fromNamespaceAndPath(id.getNamespace(), id.getName());
        return Optional.ofNullable(BuiltInRegistries.BLOCK.getValue(identifier));
    }

    private final class ShaderLightBlock implements LightBlock {
        private final List<BlockEntry> blocks;
        private final List<TagEntry> tags;

        private ShaderLightBlock(List<BlockEntry> blocks, List<TagEntry> tags) {
            this.blocks = blocks;
            this.tags = tags;
        }

        @Override
        public List<LightPredicate> listPredicates() throws CommandSyntaxException {
            loadUsedBlocks();
            ArrayList<LightPredicate> result = new ArrayList<>();

            if (blocks != null) {
                for (BlockEntry entry : blocks) {
                    lookup(entry.id()).ifPresent(block ->
                        result.add(new ShaderPredicate(block, entry.propertyPredicates())));
                }
            }

            if (tags != null) {
                for (TagEntry entry : tags) {
                    Identifier identifier = Identifier.fromNamespaceAndPath(
                        entry.id().getNamespace(), entry.id().getName()
                    );
                    TagKey<Block> key = TagKey.create(Registries.BLOCK, identifier);
                    BuiltInRegistries.BLOCK.getTag(key).ifPresent(holders -> {
                        for (Holder<Block> holder : holders) {
                            Block block = holder.value();
                            if (!usedBlocks.contains(block)) {
                                result.add(new ShaderPredicate(block, entry.propertyPredicates()));
                            }
                        }
                    });
                }
            }
            return List.copyOf(result);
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
