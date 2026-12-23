package at.redi2go.photonics.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.IntBuffer;
import org.junit.jupiter.api.Test;

final class VoxelChecksumTest {
    @Test
    void countsOccupiedVoxelsAndDetectsMisplacedData() {
        var first = VoxelChecksum.EMPTY.addSection(IntBuffer.wrap(new int[] {0, 7, 0, 9}));
        assertEquals(new VoxelChecksum(2, 7 * 3 + 9 * 7), first);
        assertNotEquals(first, VoxelChecksum.EMPTY.addSection(IntBuffer.wrap(new int[] {7, 0, 0, 9})));
    }

    @Test
    void sectionOrderDoesNotMatterAndOverflowWraps() {
        var a = IntBuffer.wrap(new int[] {Integer.MAX_VALUE, 1});
        var b = IntBuffer.wrap(new int[] {-5, Integer.MIN_VALUE});
        assertEquals(
            VoxelChecksum.EMPTY.addSection(a).addSection(b),
            VoxelChecksum.EMPTY.addSection(b).addSection(a)
        );
    }
}
