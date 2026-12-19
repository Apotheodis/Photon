package at.redi2go.photonics.client.config.lights;

import at.redi2go.photonics.client.config.Variable;
import at.redi2go.photonics.client.config.adapter.BlockAdapter;
import at.redi2go.photonics.client.config.lights.block.LightBlock;
import at.redi2go.photonics.client.config.lights.color.LightColor;
import at.redi2go.photonics.client.config.lights.falloff.LightFalloff;
import at.redi2go.photonics.client.config.lights.intensity.LightIntensity;
import at.redi2go.photonics.client.config.lights.predicate.LightPredicate;
import at.redi2go.photonics.client.config.lights.radius.LightRadius;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

/** Hierarchical light definition with inherited values and nested overrides. */
public final class LightGroup {
    LightColor color;
    LightIntensity intensity;
    LightRadius radius;
    LightFalloff falloff;
    Boolean isTraced;
    List<LightBlock> blocks;
    LinkedHashMap<String, LightGroup> overrides;

    public void recordLights(
        Variable.Owner owner,
        LightList lights,
        Map<Block, Boolean> tracedOverrides,
        int priority
    ) {
        recordLightsImpl(owner, lights, tracedOverrides, null, null, null, null, null, priority);
    }

    private void recordLightsImpl(
        Variable.Owner owner,
        LightList lights,
        Map<Block, Boolean> tracedOverrides,
        LightColor inheritedColor,
        Float inheritedIntensity,
        Float inheritedRadius,
        Float inheritedFalloff,
        Boolean inheritedTrace,
        int priority
    ) {
        LightColor resolvedColor = color == null ? inheritedColor : assignOwner(color, owner);
        Float resolvedIntensity = intensity == null ? inheritedIntensity : assignOwner(intensity, owner).get();
        Float resolvedRadius = radius == null ? inheritedRadius : assignOwner(radius, owner).get();
        Float resolvedFalloff = falloff == null ? inheritedFalloff : assignOwner(falloff, owner).get();
        Boolean resolvedTrace = isTraced == null ? inheritedTrace : isTraced;

        if (blocks != null) {
            for (LightBlock block : blocks) {
                try {
                    for (LightPredicate predicate : assignOwner(block, owner).listPredicates()) {
                        addBlock(lights, tracedOverrides, predicate, resolvedColor, resolvedIntensity,
                            resolvedRadius, resolvedFalloff, resolvedTrace, priority);
                    }
                } catch (CommandSyntaxException exception) {
                    throw new IllegalArgumentException("Invalid Photonics block selector", exception);
                }
            }
        }

        if (overrides != null) {
            for (LightGroup override : overrides.values()) {
                override.recordLightsImpl(owner, lights, tracedOverrides, resolvedColor, resolvedIntensity,
                    resolvedRadius, resolvedFalloff, resolvedTrace, priority);
            }
        }
    }

    private static <T> T assignOwner(T value, Variable.Owner owner) {
        if (value instanceof Variable<?> variable) variable.setOwner(owner);
        return value;
    }

    private static void addBlock(
        LightList lights,
        Map<Block, Boolean> tracedOverrides,
        LightPredicate predicate,
        LightColor color,
        Float intensity,
        Float radius,
        Float falloff,
        Boolean requestedTrace,
        int priority
    ) {
        Block block = predicate.block();
        String identifier = BlockAdapter.toString(block);
        Objects.requireNonNull(color, "Missing light color for " + identifier);
        Objects.requireNonNull(intensity, "Missing light intensity for " + identifier);
        Objects.requireNonNull(radius, "Missing light radius for " + identifier);
        Objects.requireNonNull(falloff, "Missing light falloff for " + identifier);
        Objects.requireNonNull(requestedTrace, "Missing is_traced value for " + identifier);

        LightPredicate resolvedPredicate = priority == 0
            ? predicate
            : new PredicateWrapper(predicate.priority() + priority, predicate);
        Boolean override = tracedOverrides.get(block);
        boolean traced = override == null ? requestedTrace : override;
        lights.add(new BlockLightInfo(resolvedPredicate, color, intensity, radius, falloff, traced, requestedTrace));
    }

    private record PredicateWrapper(int priority, LightPredicate delegate) implements LightPredicate {
        @Override public Block block() { return delegate.block(); }
        @Override public boolean test(BlockInWorld block) { return delegate.test(block); }
    }
}
