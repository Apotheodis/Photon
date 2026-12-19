package at.redi2go.photonics.client.rendering.world.position;

import java.util.Objects;

/** Mutable chunk-space coordinate for the bounded voxel registry. */
public final class PChunkPos {
    public int x;
    public int y;
    public int z;

    public PChunkPos(int x, int y, int z) {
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

    public PBlockPos toBlockPos() {
        return new PBlockPos(16 * x, 16 * y, 16 * z);
    }

    @Override
    public boolean equals(Object object) {
        return this == object || object instanceof PChunkPos pos
            && x == pos.x && y == pos.y && z == pos.z;
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, z);
    }

    @Override
    public String toString() {
        return "PChunkPos[" + x + ", " + y + ", " + z + "]";
    }
}
