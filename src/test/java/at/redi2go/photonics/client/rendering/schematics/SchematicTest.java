package at.redi2go.photonics.client.rendering.schematics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

final class SchematicTest {
    @Test
    void initializesAndOptimizesAirIncludingTheOriginVoxel() {
        Schematic schematic = new Schematic(2, 2, 2);
        schematic.initialize();

        assertEquals(Schematic.INITIALIZED, schematic.getState());
        assertTrue(AirEntry.isAirEntry(schematic.getUncheckedEntry(0, 0, 0)));

        schematic.optimize();

        int merged = schematic.getUncheckedEntry(0, 0, 0);
        assertEquals(2, AirEntry.getX2(merged));
        assertEquals(2, AirEntry.getY2(merged));
        assertEquals(2, AirEntry.getZ2(merged));
        assertEquals(Schematic.OPTIMIZED, schematic.getState());
    }

    @Test
    void resetRestoresRawBlockIdsBeforeReinitializing() {
        Schematic schematic = new Schematic(2, 2, 2);
        schematic.setEntry(1, 1, 1, 7);
        schematic.initialize();
        assertEquals(-7, schematic.getUncheckedEntry(1, 1, 1));

        schematic.optimize();
        schematic.reset();

        assertEquals(Schematic.UNINITIALIZED, schematic.getState());
        assertEquals(7, schematic.getUncheckedEntry(1, 1, 1));
        schematic.initialize();
        assertEquals(-7, schematic.getUncheckedEntry(1, 1, 1));
    }

    @Test
    void asyncOptimizationCompletesBeforeMarkingTheSchematicOptimized() {
        Schematic schematic = new Schematic(2, 2, 2);
        schematic.initialize();
        schematic.optimizeThreaded().join();

        assertEquals(Schematic.OPTIMIZED, schematic.getState());
    }

    @Test
    void resetIsRejectedWhileAsyncOptimizationIsInFlight() {
        Schematic schematic = new Schematic(2, 2, 2);
        schematic.initialize();
        AtomicReference<Runnable> queued = new AtomicReference<>();
        var future = schematic.optimizeAsync(queued::set);

        assertThrows(IllegalStateException.class, schematic::reset);
        queued.get().run();
        future.join();
        schematic.reset();
        assertEquals(Schematic.UNINITIALIZED, schematic.getState());
    }

    @Test
    void canOccludeDetectsAirOnEveryBoundaryIncludingOrigin() {
        Schematic solid = new Schematic(2, 2, 2);
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                for (int z = 0; z < 2; z++) solid.setEntry(x, y, z, 1);
            }
        }
        solid.initialize();
        assertTrue(SchematicAlgorithms.canOcclude(solid));

        Schematic withBoundaryAir = new Schematic(2, 2, 2);
        withBoundaryAir.initialize();
        assertFalse(SchematicAlgorithms.canOcclude(withBoundaryAir));
    }

    @Test
    void validatesMortonDimensionsAndOutOfBoundsAccess() {
        assertThrows(IllegalArgumentException.class, () -> new Schematic(16, 8, 8));
        assertThrows(IllegalArgumentException.class, () -> new Schematic(64, 64, 64));

        Schematic schematic = new Schematic(2, 2, 2);
        assertEquals(Integer.MAX_VALUE, schematic.getEntry(-1, 0, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> schematic.setEntry(2, 0, 0, 1));
    }
}
