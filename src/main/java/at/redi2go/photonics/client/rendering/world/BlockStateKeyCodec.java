package at.redi2go.photonics.client.rendering.world;

import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Stable resource key codec and normalization rules for block-state schematics. */
public final class BlockStateKeyCodec {
    private static final Set<String> DEFAULT_PROPERTIES =
        Set.of("persistent", "distance", "waterlogged", "occupied");
    private static final Set<String> VANILLA_RENDERED_EXACT =
        Set.of("water", "lava", "barrier", "end_portal", "end_gateway", "tripwire");

    private BlockStateKeyCodec() {
    }

    public static String encode(BlockState state) {
        if (state == null) throw new NullPointerException("state");
        StringBuilder builder = new StringBuilder(
            BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()
        );
        state.getValues().entrySet().stream()
            .filter(entry -> !DEFAULT_PROPERTIES.contains(entry.getKey().getName().toLowerCase(Locale.ROOT)))
            .sorted(Comparator.comparing(entry -> entry.getKey().getName()))
            .forEach(entry -> builder.append('-')
                .append(entry.getKey().getName().toLowerCase(Locale.ROOT))
                .append('_')
                .append(entry.getValue().toString().toLowerCase(Locale.ROOT)));
        return builder.toString();
    }

    public static BlockState decode(String encoded) {
        if (encoded == null || encoded.isBlank()) return null;
        int propertySeparator = encoded.indexOf('-');
        String blockName = propertySeparator < 0 ? encoded : encoded.substring(0, propertySeparator);
        var block = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(blockName));
        if (block.isEmpty()) return null;

        for (BlockState state : block.get().getStateDefinition().getPossibleStates()) {
            if (encode(state).equals(encoded)) return state;
        }
        return null;
    }

    public static BlockState cleanUp(BlockState state, boolean voxelizeVanillaRendered) {
        if (state == null || state.isAir()) return null;
        if (!voxelizeVanillaRendered && isVanillaRendered(state.getBlock())) return null;
        if ("note_block".equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath())) {
            return state.getBlock().defaultBlockState();
        }
        return state;
    }

    public static boolean isVanillaRendered(Block block) {
        Identifier key = BuiltInRegistries.BLOCK.getKey(block);
        if (!"minecraft".equals(key.getNamespace())) return false;
        String path = key.getPath();
        return VANILLA_RENDERED_EXACT.contains(path)
            || path.endsWith("_head")
            || path.endsWith("_wall_head")
            || path.endsWith("_sign")
            || path.endsWith("_wall_sign")
            || path.endsWith("_hanging_sign")
            || path.endsWith("_wall_hanging_sign")
            || path.endsWith("_banner")
            || path.endsWith("_wall_banner");
    }
}
