package at.redi2go.photonics.client.rendering.world.position;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

final class VoxelPositionTest {
    @Test
    void convertsNegativeBlockCoordinatesWithFloorDivision() {
        PBlockPos blocks = new PBlockPos(-1, -16, -17);

        assertEquals(new PChunkPos(-1, -1, -2), blocks.toChunkPos());
        assertEquals(new LightNodePos(-1, -2, -3),
            new PBlockPos(-1, -9, -17).toLightPos(8, new PBlockPos(0, 0, 0)));
    }

    @Test
    void convertsBetweenChunkBlockAndNodeCoordinates() {
        PChunkPos chunk = new PChunkPos(-2, 3, 4);
        assertEquals(new PBlockPos(-32, 48, 64), chunk.toBlockPos());

        LightNodePos node = new LightNodePos(-2, 3, 4);
        assertEquals(new PBlockPos(-7, 29, 41),
            node.toBlockPos(8, new PBlockPos(9, 5, 9)));
        assertEquals(new Vector3i(-1, 2, 3), new PBlockPos(-1, 2, 3).toVector());
    }

    @Test
    void rejectsInvalidNodeSizesAndDetectsCoordinateOverflow() {
        assertThrows(IllegalArgumentException.class,
            () -> new PBlockPos(0, 0, 0).toLightPos(0, new PBlockPos(0, 0, 0)));
        assertThrows(IllegalArgumentException.class,
            () -> new LightNodePos(1, 1, 1).toBlockPos(-1, new PBlockPos(0, 0, 0)));
        assertThrows(ArithmeticException.class,
            () -> new LightNodePos(Integer.MAX_VALUE, 0, 0)
                .toBlockPos(2, new PBlockPos(0, 0, 0)));
    }

    @Test
    void coordinateEqualityAndHashCodesUseAllAxes() {
        PBlockPos a = new PBlockPos(1, 2, 3);
        PBlockPos b = new PBlockPos(1, 2, 3);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertEquals(new PChunkPos(1, 2, 3), new PChunkPos(1, 2, 3));
        assertEquals(new LightNodePos(1, 2, 3), new LightNodePos(1, 2, 3));
    }
}
