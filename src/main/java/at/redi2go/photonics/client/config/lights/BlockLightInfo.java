package at.redi2go.photonics.client.config.lights;

import at.redi2go.photonics.client.config.lights.color.LightColor;
import at.redi2go.photonics.client.config.lights.predicate.LightPredicate;
import java.util.Objects;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

public final class BlockLightInfo implements Comparable<BlockLightInfo> {
    public static final Vector3f LUMINANCE_COEF = new Vector3f(0.2126F, 0.7152F, 0.0722F);

    private final LightPredicate predicate;
    private final LightColor color;
    private final float intensity;
    private final float radius;
    private final float falloff;
    private final boolean isTraced;
    private final boolean requestedTrace;
    private final float adjustedIntensity;
    private final float luminanceDotColor;
    private final float radiusReciprocal;
    private final float blockRadius;

    public BlockLightInfo(
        LightPredicate predicate,
        LightColor color,
        float intensity,
        float radius,
        float falloff,
        boolean isTraced,
        boolean requestedTrace
    ) {
        this.predicate = Objects.requireNonNull(predicate, "predicate");
        this.color = Objects.requireNonNull(color, "color");
        this.intensity = intensity;
        this.radius = radius;
        this.falloff = falloff;
        this.isTraced = isTraced;
        this.requestedTrace = requestedTrace;
        this.adjustedIntensity = intensity / 100.0F;
        this.luminanceDotColor = colorVector().dot(LUMINANCE_COEF);
        this.radiusReciprocal = radius == 0.0F ? Float.POSITIVE_INFINITY : 1.0F / radius;
        this.blockRadius = getBlockRadius(colorVector(), new Vector2f(0.9F, radiusReciprocal), falloff);
    }

    public Block block() { return predicate.block(); }
    public float intensity() { return intensity; }
    public float radius() { return radius; }
    public float falloff() { return falloff; }
    public boolean isTraced() { return isTraced; }
    public boolean requestedTrace() { return requestedTrace; }
    public float radiusInBlocks() { return blockRadius; }

    public boolean emitsLight(BlockPos position, LevelReader level) {
        return predicate.test(new BlockInWorld(level, position, false));
    }

    public float luminanceFrom(Vector3f lightPosition, Vector3f samplePosition) {
        float dx = samplePosition.x - lightPosition.x;
        float dy = samplePosition.y - lightPosition.y;
        float dz = samplePosition.z - lightPosition.z;
        float distanceSquared = (dx * dx + dy * dy + dz * dz) * falloff;
        return luminanceDotColor / (0.9F + distanceSquared * radiusReciprocal);
    }

    public Vector3f colorVector() {
        return color.toVec3f().mul(adjustedIntensity);
    }

    public Vector2f attenuationVector() {
        return new Vector2f(0.9F, radiusReciprocal);
    }

    public Vector4f[] toVector4Array(Vector3f position, int blockId) {
        return new Vector4f[] {
            new Vector4f(position, Float.intBitsToFloat(blockId)),
            new Vector4f(colorVector(), intensity / 100.0F),
            new Vector4f(attenuationVector(), falloff, radiusInBlocks())
        };
    }

    @Override
    public int compareTo(BlockLightInfo other) {
        return predicate.compareTo(other.predicate);
    }

    public static float getBlockRadius(Vector3f color, Vector2f attenuation, float falloff) {
        if (falloff <= 0.0F || attenuation.y == 0.0F) return 0.0F;
        return (float) Math.sqrt(Math.max(0.0F,
            (color.dot(LUMINANCE_COEF) / 0.001F - attenuation.x) / attenuation.y / falloff));
    }
}
