package at.redi2go.photonics.client.rendering.world.position;

import java.util.Objects;
import org.joml.Vector3i;

/** Mutable block-space coordinate used by the voxel world registry. */
public final class PBlockPos {
    public int x;
    public int y;
    public int z;

    public PBlockPos(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void add(int x, int y, int z) {
        this.x += x;
        this.y += y;
        this.z += z;
    }

    public void sub(int x, int y, int z) {
        this.x -= x;
        this.y -= y;
        this.z -= z;
    }

    public void min(int x, int y, int z) {
        this.x = Math.min(this.x, x);
        this.y = Math.min(this.y, y);
        this.z = Math.min(this.z, z);
    }

    public void max(int x, int y, int z) {
        this.x = Math.max(this.x, x);
        this.y = Math.max(this.y, y);
        this.z = Math.max(this.z, z);
    }

    public void scale(int x, int y, int z) {
        this.x *= x;
        this.y *= y;
        this.z *= z;
    }

    public PChunkPos toChunkPos() {
        return new PChunkPos(
            Math.floorDiv(x, 16),
            Math.floorDiv(y, 16),
            Math.floorDiv(z, 16)
        );
    }

    /** Converts to a light-node coordinate using floor semantics for negatives. */
    public LightNodePos toLightPos(int nodeSize, PBlockPos offset) {
        if (nodeSize <= 0) throw new IllegalArgumentException("nodeSize must be positive");
        Objects.requireNonNull(offset, "offset");
        return new LightNodePos(
            Math.floorDiv(x - offset.x, nodeSize),
            Math.floorDiv(y - offset.y, nodeSize),
            Math.floorDiv(z - offset.z, nodeSize)
        );
    }

    public Vector3i toVector() {
        return new Vector3i(x, y, z);
    }

    @Override
    public boolean equals(Object object) {
        return this == object || object instanceof PBlockPos pos
            && x == pos.x && y == pos.y && z == pos.z;
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, z);
    }

    @Override
    public String toString() {
        return "PBlockPos[" + x + ", " + y + ", " + z + "]";
    }
}
