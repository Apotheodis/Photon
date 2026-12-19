package at.redi2go.photonics.client.magicavoxel;

import at.redi2go.photonics.client.rendering.schematics.Schematic;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Writer for MagicaVoxel VOX chunk streams and Photonics schematics. */
public final class VoxWriter {
    private static final Map<Class<?>, Integer> CHUNK_WRITE_ORDER = Map.of(
        MagicaVox.Size.class, 0,
        MagicaVox.Voxels.class, 1,
        MagicaVox.Palette.class, 2
    );

    private VoxWriter() {
    }

    public static void writeFromSchematic(Schematic schematic, OutputStream outputStream) {
        if (schematic == null || outputStream == null) throw new NullPointerException();
        if (schematic.getState() != Schematic.UNINITIALIZED) {
            throw new IllegalStateException("VOX export requires raw, uninitialized schematic data");
        }

        MagicaVox.Size size = new MagicaVox.Size();
        size.width = schematic.getWidth();
        size.height = schematic.getHeight();
        size.depth = schematic.getDepth();

        MagicaVox.Voxels voxels = new MagicaVox.Voxels();
        voxels.size = size;
        voxels.voxels = new byte[Math.multiplyExact(
            Math.multiplyExact(size.width, size.height), size.depth
        )];

        MagicaVox.Palette palette = new MagicaVox.Palette();
        palette.colors = new int[256];
        populateVoxels(schematic, voxels, palette);

        MagicaVox.Chunk sizeChunk = chunk(MagicaVox.Size.IDENTIFIER, size);
        MagicaVox.Chunk voxelChunk = chunk(MagicaVox.Voxels.IDENTIFIER, voxels);
        MagicaVox.Chunk paletteChunk = chunk(MagicaVox.Palette.IDENTIFIER, palette);
        MagicaVox.Chunk root = new MagicaVox.Chunk();
        root.id = "MAIN";
        root.content = "MAIN";
        root.children = Map.of(
            MagicaVox.Size.class, List.of(sizeChunk),
            MagicaVox.Voxels.class, List.of(voxelChunk),
            MagicaVox.Palette.class, List.of(paletteChunk)
        );

        MagicaVox.Vox vox = new MagicaVox.Vox();
        vox.version = 200;
        vox.main = root;
        writeFromVox(vox, outputStream);
    }

    public static void writeFromVox(MagicaVox.Vox vox, OutputStream outputStream) {
        if (vox == null || vox.main == null || outputStream == null) throw new NullPointerException();
        OutputBuffer buffer = new OutputBuffer(MagicaVox.BYTE_ORDER);
        writeString(buffer, "VOX ");
        buffer.putInt(vox.version);
        buffer.put(writeChunk(vox.main).array());
        try {
            outputStream.write(buffer.array());
        } catch (IOException failure) {
            throw new UncheckedIOException("Could not write VOX stream", failure);
        }
    }

    private static MagicaVox.Chunk chunk(String id, Object content) {
        MagicaVox.Chunk chunk = new MagicaVox.Chunk();
        chunk.id = id;
        chunk.content = content;
        chunk.children = Map.of();
        return chunk;
    }

    private static OutputBuffer writeChunk(MagicaVox.Chunk chunk) {
        OutputBuffer output = new OutputBuffer(MagicaVox.BYTE_ORDER);
        writeString(output, chunk.id);
        OutputBuffer content = writeContent(chunk.id, chunk.content);
        OutputBuffer children = new OutputBuffer(MagicaVox.BYTE_ORDER);

        if (chunk.children != null) {
            chunk.children.entrySet().stream()
                .sorted(Comparator.comparingInt(entry ->
                    CHUNK_WRITE_ORDER.getOrDefault(entry.getKey(), 100)))
                .forEach(entry -> entry.getValue().forEach(child ->
                    children.put(writeChunk(child).array())));
        }

        output.putInt(content.getIndex());
        output.putInt(children.getIndex());
        output.put(content.array());
        output.put(children.array());
        return output;
    }

    private static OutputBuffer writeContent(String id, Object content) {
        OutputBuffer output = new OutputBuffer(MagicaVox.BYTE_ORDER);
        switch (id) {
            case "MAIN":
                break;
            case "SIZE": {
                MagicaVox.Size size = (MagicaVox.Size) content;
                output.putInt(size.width);
                output.putInt(size.depth);
                output.putInt(size.height);
                break;
            }
            case "XYZI": {
                MagicaVox.Voxels voxels = (MagicaVox.Voxels) content;
                MagicaVox.Size size = voxels.size;
                int count = 0;
                for (byte value : voxels.voxels) if (value != 0) count++;
                output.putInt(count);
                for (int x = 0; x < size.width; x++) {
                    for (int y = 0; y < size.height; y++) {
                        for (int z = 0; z < size.depth; z++) {
                            int paletteIndex = voxels.get(x, y, z);
                            if (paletteIndex != 0) {
                                output.put((byte) x);
                                output.put((byte) y);
                                output.put((byte) z);
                                output.put((byte) paletteIndex);
                            }
                        }
                    }
                }
                break;
            }
            case "RGBA": {
                MagicaVox.Palette palette = (MagicaVox.Palette) content;
                if (palette.colors == null || palette.colors.length != 256) {
                    throw new IllegalArgumentException("VOX palette must contain 256 colors");
                }
                output.putInt(palette.colors);
                break;
            }
            case "nTRN":
            case "nGRP":
            case "nSHP":
            case "LAYR":
            case "MATL":
            case "rOBJ":
            case "rCAM":
            case "NOTE":
            case "IMAP":
                break;
            default:
                throw new IllegalArgumentException("Unsupported VOX chunk type: " + id);
        }
        return output;
    }

    private static void writeString(OutputBuffer output, String value) {
        output.put(value.getBytes(StandardCharsets.US_ASCII));
    }

    private static void populateVoxels(
        Schematic schematic,
        MagicaVox.Voxels voxels,
        MagicaVox.Palette palette
    ) {
        Map<Integer, Integer> paletteIndices = new HashMap<>();
        List<Integer> paletteColors = new ArrayList<>(255);
        MagicaVox.Size size = voxels.size;

        for (int x = 0; x < size.width; x++) {
            for (int y = 0; y < size.height; y++) {
                for (int z = 0; z < size.depth; z++) {
                    int entry = schematic.getEntry(x, y, z);
                    if (entry == 0) continue;

                    float[] color = MagicaVox.unpackNormalized(entry);
                    color[3] = 1.0F - color[3] * 2.0F;
                    int packedColor = MagicaVox.packNormalized(color);
                    Integer paletteIndex = paletteIndices.get(packedColor);

                    if (paletteIndex == null) {
                        if (paletteColors.size() < 255) {
                            paletteIndex = paletteColors.size();
                            paletteColors.add(packedColor);
                            paletteIndices.put(packedColor, paletteIndex);
                        } else {
                            paletteIndex = findNearestPaletteColor(packedColor, paletteColors);
                        }
                    }
                    voxels.set(x, y, z, paletteIndex + 1);
                }
            }
        }

        for (int i = 0; i < paletteColors.size(); i++) {
            palette.colors[i] = paletteColors.get(i);
        }
    }

    private static int findNearestPaletteColor(int color, List<Integer> palette) {
        float[] target = MagicaVox.unpackNormalized(color);
        float bestDistance = Float.POSITIVE_INFINITY;
        int bestIndex = 0;
        for (int i = 0; i < palette.size(); i++) {
            float[] candidate = MagicaVox.unpackNormalized(palette.get(i));
            float dr = target[0] - candidate[0];
            float dg = target[1] - candidate[1];
            float db = target[2] - candidate[2];
            float da = target[3] - candidate[3];
            float distance = dr * dr + dg * dg + db * db + da * da;
            if (distance < bestDistance) {
                bestDistance = distance;
                bestIndex = i;
            }
        }
        return bestIndex;
    }
}
