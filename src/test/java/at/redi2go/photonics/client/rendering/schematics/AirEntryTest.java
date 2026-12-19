package at.redi2go.photonics.client.rendering.schematics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class AirEntryTest {
    @Test
    void zeroIsAValidAirEntryAndBoundsRoundTrip() {
        int origin = AirEntry.toAirEntry(0, 0, 0, 1, 1, 1);
        assertEquals(0, origin);
        assertTrue(AirEntry.isAirEntry(origin));
        assertFalse(AirEntry.isData(origin));

        int full = AirEntry.toAirEntry(0, 0, 0, 32, 32, 32);
        assertEquals(0, AirEntry.getX1(full));
        assertEquals(0, AirEntry.getY1(full));
        assertEquals(0, AirEntry.getZ1(full));
        assertEquals(32, AirEntry.getX2(full));
        assertEquals(32, AirEntry.getY2(full));
        assertEquals(32, AirEntry.getZ2(full));
    }

    @Test
    void distinguishesNegativeBlockDataAndOutOfBoundsSentinel() {
        assertTrue(AirEntry.isData(-1));
        assertTrue(AirEntry.isData(Integer.MAX_VALUE));
        assertFalse(AirEntry.isAirEntry(Integer.MAX_VALUE));
        assertEquals(-42, AirEntry.toData(42));
        assertEquals(42, AirEntry.fromData(-42));
    }

    @Test
    void rejectsInvalidAirBounds() {
        assertThrows(IllegalArgumentException.class,
            () -> AirEntry.toAirEntry(0, 0, 0, 0, 1, 1));
        assertThrows(IllegalArgumentException.class,
            () -> AirEntry.toAirEntry(0, 0, 0, 33, 1, 1));
    }
}
