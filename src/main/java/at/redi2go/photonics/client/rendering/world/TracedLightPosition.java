package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.config.lights.BlockLightInfo;
import java.util.Objects;

/** Stable key data for a traced block-light position. */
public record TracedLightPosition(int blockId, BlockLightInfo lightInfo) {
    public TracedLightPosition {
        Objects.requireNonNull(lightInfo, "lightInfo");
    }
}
