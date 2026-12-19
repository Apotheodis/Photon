package at.redi2go.photonics.client.rendering.world;

import java.util.Objects;
import org.joml.Vector3i;
import at.redi2go.photonics.client.config.lights.BlockLightInfo;

/** Describes the before/after light record at one changed world position. */
public final class LightInvalidation {
    public final Vector3i pos;
    public BlockLightInfo before;
    public BlockLightInfo after;
    public int beforeIndex = -1;
    public int afterIndex = -1;

    public LightInvalidation(Vector3i pos) {
        this.pos = new Vector3i(Objects.requireNonNull(pos, "pos"));
    }
}
