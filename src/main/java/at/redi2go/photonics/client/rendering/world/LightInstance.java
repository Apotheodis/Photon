package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.config.lights.BlockLightInfo;
import java.util.Objects;
import org.joml.Vector3f;

/** CPU-side light record consumed by voxel registry and GPU packing stages. */
public final class LightInstance {
    private final int blockId;
    private final Vector3f position;
    private final BlockLightInfo type;
    private int index = -1;

    public LightInstance(int blockId, Vector3f position, BlockLightInfo type) {
        this.blockId = blockId;
        this.position = new Vector3f(Objects.requireNonNull(position, "position"));
        this.type = Objects.requireNonNull(type, "type");
    }

    public int blockId() {
        return blockId;
    }

    public Vector3f position() {
        return new Vector3f(position);
    }

    public BlockLightInfo type() {
        return type;
    }

    public int index() {
        return index;
    }

    public void setIndex(int index) {
        if (index < -1) throw new IllegalArgumentException("index must be -1 or non-negative");
        this.index = index;
    }

    public long blockPositionKey() {
        return new net.minecraft.core.BlockPos(
            (int) Math.floor(position.x),
            (int) Math.floor(position.y),
            (int) Math.floor(position.z)
        ).asLong();
    }

    public float luminanceFrom(Vector3f samplePosition) {
        return type.luminanceFrom(position, samplePosition);
    }

    public LightInstance withIndex(int index) {
        LightInstance copy = new LightInstance(blockId, position, type);
        copy.setIndex(index);
        return copy;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) return true;
        if (!(object instanceof LightInstance that)) return false;
        return Objects.equals(position, that.position) && Objects.equals(type, that.type);
    }

    @Override
    public int hashCode() {
        return Objects.hash(position, type);
    }

    @Override
    public String toString() {
        return "LightInstance[position=" + position + ", type=" + type + "]";
    }
}
