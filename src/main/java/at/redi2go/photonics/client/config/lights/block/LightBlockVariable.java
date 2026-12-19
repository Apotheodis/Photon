package at.redi2go.photonics.client.config.lights.block;

import at.redi2go.photonics.client.config.Variable;
import at.redi2go.photonics.client.config.lights.predicate.LightPredicate;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

public final class LightBlockVariable extends Variable<LightBlock> implements LightBlock {
    private final int priority;

    protected LightBlockVariable(String name, int priority) {
        super(name, LightBlock.TYPE);
        this.priority = priority;
    }

    @Override
    public List<LightPredicate> listPredicates() throws CommandSyntaxException {
        List<LightPredicate> resolved = actual().listPredicates();
        if (priority == Integer.MIN_VALUE) return resolved;
        return resolved.stream()
            .map(predicate -> new PredicateWrapper(priority, predicate))
            .collect(Collectors.toUnmodifiableList());
    }

    private record PredicateWrapper(int priority, LightPredicate delegate) implements LightPredicate {
        @Override public Block block() { return delegate.block(); }
        @Override public boolean test(BlockInWorld block) { return delegate.test(block); }
    }
}
