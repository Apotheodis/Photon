package at.redi2go.photonics.client.config.lights.predicate;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.blocks.BlockStateParser.BlockResult;
import net.minecraft.commands.arguments.blocks.BlockStateParser.TagResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

public interface LightPredicate extends Comparable<LightPredicate> {
    int NORMAL_PRIORITY = 0;
    int DEFAULT_PRIORITY = Integer.MIN_VALUE;

    Block block();
    int priority();
    boolean test(BlockInWorld block);

    @Override
    default int compareTo(LightPredicate other) {
        return Integer.compare(priority(), other.priority());
    }

    static List<LightPredicate> parse(String value, int priority) throws CommandSyntaxException {
        return BlockStateParser.parseForTesting(BuiltInRegistries.BLOCK, value, true)
            .map(
                blockResult -> fromBlockResult(priority, blockResult),
                tagResult -> fromTagResult(priority, tagResult)
            );
    }

    private static List<LightPredicate> fromBlockResult(int priority, BlockResult result) {
        if (BasicLightPredicate.isBasic(result) && priority == DEFAULT_PRIORITY) {
            return List.of(new BasicLightPredicate(result.blockState().getBlock(), priority));
        }
        int resolvedPriority = priority == DEFAULT_PRIORITY ? NORMAL_PRIORITY : priority;
        return List.of(new LightPredicateImpl(
            result.blockState(),
            List.copyOf(result.properties().keySet()),
            result.nbt(),
            resolvedPriority
        ));
    }

    private static List<LightPredicate> fromTagResult(int priority, TagResult result) {
        if (BasicLightPredicate.isBasic(result) && priority == DEFAULT_PRIORITY) {
            return result.tag().stream()
                .map(holder -> new BasicLightPredicate(holder.value(), priority))
                .collect(Collectors.toUnmodifiableList());
        }
        int resolvedPriority = priority == DEFAULT_PRIORITY ? NORMAL_PRIORITY : priority;
        return result.tag().stream()
            .map(holder -> new TagLightPredicate(
                holder.value(),
                result.nbt(),
                result.vagueProperties(),
                resolvedPriority
            ))
            .collect(Collectors.toUnmodifiableList());
    }
}
