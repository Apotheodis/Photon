package at.redi2go.photonics.client.magicavoxel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import at.redi2go.photonics.client.rendering.schematics.Schematic;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.BufferUnderflowException;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class VoxFormatTest {
    @Test
    void readsChunkTreeAndConvertsVoxelPaletteToSchematic() {
        byte[] bytes = write(sampleVox(true));
        MagicaVox.Vox parsed = VoxReader.readToVox(new ByteArrayInputStream(bytes));

        assertEquals(200, parsed.version);
        MagicaVox.Size size = (MagicaVox.Size) parsed.main.get(MagicaVox.Size.class).get(0).content;
        MagicaVox.Voxels voxels = (MagicaVox.Voxels) parsed.main.get(MagicaVox.Voxels.class).get(0).content;
        assertEquals(2, size.width);
        assertEquals(2, size.height);
        assertEquals(2, size.depth);
        assertEquals(3, voxels.get(1, 0, 1));
    }

    @Test
    void readToSchematicPreservesVoxelCoordinatesAndRgb() {
        byte[] bytes = write(sampleVox(true));
        Schematic schematic = VoxReader.readToSchematic(new ByteArrayInputStream(bytes));

        assertEquals(0, schematic.getState());
        assertEquals(0, schematic.getEntry(0, 0, 0));
        assertEquals(0x000000ff, schematic.getEntry(1, 0, 1));
    }

    @Test
    void writerDeduplicatesPaletteColorsAndRoundTripsSchematic() {
        Schematic source = new Schematic(2, 2, 2);
        int red = MagicaVox.packNormalized(new float[] { 1.0F, 0.0F, 0.0F, 0.25F });
        source.setEntry(0, 0, 0, red);
        source.setEntry(1, 0, 0, red);

        byte[] bytes = writeSchematic(source);
        MagicaVox.Vox parsed = VoxReader.readToVox(new ByteArrayInputStream(bytes));
        MagicaVox.Voxels voxels = (MagicaVox.Voxels) parsed.main.get(MagicaVox.Voxels.class).get(0).content;

        assertEquals(voxels.get(0, 0, 0), voxels.get(1, 0, 0));
        assertNotEquals(0, voxels.get(0, 0, 0));

        Schematic roundTrip = VoxReader.readToSchematic(new ByteArrayInputStream(bytes));
        assertEquals(red, roundTrip.getEntry(0, 0, 0));
        assertEquals(red, roundTrip.getEntry(1, 0, 0));
    }

    @Test
    void rejectsInvalidMagicTruncatedChunksAndUnsupportedSchematicDimensions() {
        assertThrows(IllegalArgumentException.class,
            () -> VoxReader.readToVox(new ByteArrayInputStream(new byte[] { 1, 2, 3, 4 })));
        assertThrows(BufferUnderflowException.class,
            () -> VoxReader.readToVox(new ByteArrayInputStream(new byte[] { 'V', 'O', 'X', ' ' })));

        MagicaVox.Vox nonCube = sampleVox(true);
        MagicaVox.Size size = (MagicaVox.Size) nonCube.main.get(MagicaVox.Size.class).get(0).content;
        size.width = 3;
        size.depth = 2;
        size.height = 2;
        MagicaVox.Voxels voxels = (MagicaVox.Voxels) nonCube.main.get(MagicaVox.Voxels.class).get(0).content;
        voxels.size = size;
        voxels.voxels = new byte[12];
        assertThrows(IllegalArgumentException.class,
            () -> VoxReader.readToSchematic(new ByteArrayInputStream(write(nonCube))));
    }

    @Test
    void inputBufferRejectsTruncatedReadsAndSlices() {
        InputBuffer buffer = new InputBuffer(ByteOrder.LITTLE_ENDIAN, new byte[] { 1, 2, 3 });
        assertThrows(BufferUnderflowException.class, buffer::getInt);
        assertThrows(BufferUnderflowException.class, () -> buffer.slice(4));
    }

    private static MagicaVox.Vox sampleVox(boolean includePalette) {
        MagicaVox.Size size = new MagicaVox.Size();
        size.width = 2;
        size.height = 2;
        size.depth = 2;

        MagicaVox.Voxels voxels = new MagicaVox.Voxels();
        voxels.size = size;
        voxels.voxels = new byte[8];
        voxels.set(1, 0, 1, 3);

        MagicaVox.Chunk sizeChunk = chunk("SIZE", size);
        MagicaVox.Chunk voxelChunk = chunk("XYZI", voxels);
        MagicaVox.Chunk root = new MagicaVox.Chunk();
        root.id = "MAIN";
        root.content = "MAIN";
        if (includePalette) {
            MagicaVox.Palette palette = new MagicaVox.Palette();
            palette.colors = new int[256];
            palette.colors[2] = MagicaVox.packNormalized(new float[] { 1, 0, 0, 1 });
            root.children = Map.of(
                MagicaVox.Size.class, List.of(sizeChunk),
                MagicaVox.Voxels.class, List.of(voxelChunk),
                MagicaVox.Palette.class, List.of(chunk("RGBA", palette))
            );
        } else {
            root.children = Map.of(
                MagicaVox.Size.class, List.of(sizeChunk),
                MagicaVox.Voxels.class, List.of(voxelChunk)
            );
        }

        MagicaVox.Vox vox = new MagicaVox.Vox();
        vox.version = 200;
        vox.main = root;
        return vox;
    }

    private static MagicaVox.Chunk chunk(String id, Object content) {
        MagicaVox.Chunk chunk = new MagicaVox.Chunk();
        chunk.id = id;
        chunk.content = content;
        chunk.children = Map.of();
        return chunk;
    }

    private static byte[] write(MagicaVox.Vox vox) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        VoxWriter.writeFromVox(vox, output);
        return output.toByteArray();
    }

    private static byte[] writeSchematic(Schematic schematic) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        VoxWriter.writeFromSchematic(schematic, output);
        return output.toByteArray();
    }
}
