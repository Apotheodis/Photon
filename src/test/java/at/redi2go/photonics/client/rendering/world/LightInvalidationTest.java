package at.redi2go.photonics.client.rendering.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

final class LightInvalidationTest {
    @Test
    void storesAnIndependentPositionSnapshotAndInitializesIndices() {
        Vector3i source = new Vector3i(1, 2, 3);
        LightInvalidation invalidation = new LightInvalidation(source);

        source.set(9, 9, 9);

        assertEquals(new Vector3i(1, 2, 3), invalidation.pos);
        assertNotSame(source, invalidation.pos);
        assertEquals(-1, invalidation.beforeIndex);
        assertEquals(-1, invalidation.afterIndex);
    }
}
