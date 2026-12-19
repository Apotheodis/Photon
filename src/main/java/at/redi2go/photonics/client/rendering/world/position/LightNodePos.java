package at.redi2go.photonics.client.rendering.world.position;

import java.util.Objects;

/** Mutable coordinate in the light-binning grid. */
public final class LightNodePos {
    public int x;
    public int y;
    public int z;

    public LightNodePos(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public LightNodePos(LightNodePos position) {
        this(position.x, position.y, position.z);
    }

    public void add(int x, int y, int z) {
        this.x += x;
        this.y += y;
        this.z += z;
    }

    public void add(int scalar) {
        add(scalar, scalar, scalar);
    }

    public void sub(int x, int y, int z) {
        this.x -= x;
        this.y -= y;
        this.z -= z;
    }

    public void sub(int scalar) {
        sub(scalar, scalar, scalar);
    }

    public PBlockPos toBlockPos(int nodeSize, PBlockPos offset) {
        if (nodeSize <= 0) throw new IllegalArgumentException("nodeSize must be positive");
        Objects.requireNonNull(offset, "offset");
        return new PBlockPos(
            Math.addExact(Math.multiplyExact(x, nodeSize), offset.x),
            Math.addExact(Math.multiplyExact(y, nodeSize), offset.y),
            Math.addExact(Math.multiplyExact(z, nodeSize), offset.z)
        );
    }

    @Override
    public boolean equals(Object object) {
        return this == object || object instanceof LightNodePos pos
            && x == pos.x && y == pos.y && z == pos.z;
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, z);
    }

    @Override
    public String toString() {
        return "LightNodePos[" + x + ", " + y + ", " + z + "]";
    }
}
