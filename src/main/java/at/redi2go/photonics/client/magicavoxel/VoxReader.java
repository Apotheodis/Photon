package at.redi2go.photonics.client.magicavoxel;

import at.redi2go.photonics.client.rendering.schematics.Schematic;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bounds-checked reader for MagicaVoxel VOX v150/v200 chunk streams. */
public final class VoxReader {
    private VoxReader() {
    }

    public static Schematic readToSchematic(InputStream inputStream) {
        MagicaVox.Vox vox = readToVox(inputStream);
        MagicaVox.Chunk main = vox.main;
        MagicaVox.Size size = first(main, MagicaVox.Size.class);
        MagicaVox.Voxels voxels = first(main, MagicaVox.Voxels.class);
        MagicaVox.Palette palette = optionalFirst(main, MagicaVox.Palette.class);
        if (palette == null) palette = MagicaVox.DEFAULT_PALETTE;

        if (!Schematic.arePowerOf2Dimensions(size.width, size.height, size.depth)) {
            throw new IllegalArgumentException(
                "Photonics block schematics require equal power-of-two VOX dimensions up to 32"
            );
        }

        Schematic schematic = new Schematic(size.width, size.height, size.depth);
        for (int x = 0; x < size.width; x++) {
            for (int y = 0; y < size.height; y++) {
                for (int z = 0; z < size.depth; z++) {
                    int paletteIndex = voxels.get(x, y, z);
                    if (paletteIndex == 0) continue;
                    if (paletteIndex > 256) {
                        throw new IllegalArgumentException("VOX palette index exceeds 256");
                    }
                    float[] color = MagicaVox.unpackNormalized(palette.get(paletteIndex));
                    color[3] = 0.5F - color[3] * 0.5F;
                    schematic.setEntry(x, y, z, MagicaVox.packNormalized(color));
                }
            }
        }
        return schematic;
    }

    public static MagicaVox.Vox readToVox(InputStream inputStream) {
        if (inputStream == null) throw new NullPointerException("inputStream");
        final byte[] bytes;
        try {
            bytes = inputStream.readAllBytes();
        } catch (IOException failure) {
            throw new UncheckedIOException("Could not read VOX stream", failure);
        }

        InputBuffer buffer = new InputBuffer(MagicaVox.BYTE_ORDER, bytes);
        if (!readString(buffer, 4).equals("VOX ")) {
            throw new IllegalArgumentException("Invalid VOX magic header");
        }
        MagicaVox.Vox vox = new MagicaVox.Vox();
        vox.version = buffer.getInt();
        vox.main = readChunk(null, buffer);
        if (!"MAIN".equals(vox.main.id)) {
            throw new IllegalArgumentException("VOX root chunk must be MAIN");
        }
        if (buffer.isAvailable()) {
            throw new IllegalArgumentException("Trailing bytes after VOX MAIN chunk");
        }
        return vox;
    }

    private static MagicaVox.Chunk readChunk(MagicaVox.Chunk parent, InputBuffer input) {
        MagicaVox.Chunk chunk = new MagicaVox.Chunk();
        chunk.id = readString(input, 4);
        int contentSize = input.getInt();
        int childrenSize = input.getInt();
        if (contentSize < 0 || childrenSize < 0
            || (long) contentSize + childrenSize > input.available()) {
            throw new IllegalArgumentException("Invalid VOX chunk lengths for " + chunk.id);
        }

        InputBuffer content = input.slice(contentSize);
        InputBuffer children = input.slice(childrenSize);
        chunk.children = new HashMap<>();

        while (children.isAvailable()) {
            MagicaVox.Chunk child = readChunk(chunk, children);
            if (child.content != null) {
                chunk.children.computeIfAbsent(child.content.getClass(), ignored -> new ArrayList<>()).add(child);
            }
        }

        chunk.content = readContent(parent, chunk.id, content);
        if (content.isAvailable()) {
            throw new IllegalArgumentException("Unconsumed VOX content bytes in " + chunk.id);
        }
        return chunk;
    }

    private static Object readContent(MagicaVox.Chunk parent, String id, InputBuffer buffer) {
        switch (id) {
            case "MAIN":
                return id;
            case "SIZE": {
                if (buffer.available() != 12) throw new IllegalArgumentException("SIZE chunk must contain 12 bytes");
                MagicaVox.Size size = new MagicaVox.Size();
                size.width = buffer.getInt();
                size.depth = buffer.getInt();
                size.height = buffer.getInt();
                if (size.width <= 0 || size.height <= 0 || size.depth <= 0) {
                    throw new IllegalArgumentException("VOX dimensions must be positive");
                }
                return size;
            }
            case "XYZI": {
                MagicaVox.Size size = first(parent, MagicaVox.Size.class);
                if (buffer.available() < Integer.BYTES) throw new IllegalArgumentException("XYZI chunk is missing voxel count");
                int count = buffer.getInt();
                if (count < 0 || (long) count * 4 != buffer.available()) {
                    throw new IllegalArgumentException("XYZI voxel count does not match chunk length");
                }
                MagicaVox.Voxels voxels = new MagicaVox.Voxels();
                voxels.size = size;
                voxels.voxels = new byte[Math.multiplyExact(Math.multiplyExact(size.width, size.height), size.depth)];
                for (int i = 0; i < count; i++) {
                    int x = buffer.get() & 0xFF;
                    int y = buffer.get() & 0xFF;
                    int z = buffer.get() & 0xFF;
                    int paletteIndex = buffer.get() & 0xFF;
                    if (x >= size.width || y >= size.height || z >= size.depth || paletteIndex == 0) {
                        throw new IllegalArgumentException("XYZI voxel coordinate or palette index is invalid");
                    }
                    voxels.set(x, y, z, paletteIndex);
                }
                return voxels;
            }
            case "RGBA": {
                if (buffer.available() != 256 * Integer.BYTES) {
                    throw new IllegalArgumentException("RGBA palette must contain exactly 256 colors");
                }
                MagicaVox.Palette palette = new MagicaVox.Palette();
                palette.colors = new int[256];
                buffer.getInt(palette.colors);
                return palette;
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
                buffer.skipRemaining();
                return null;
            default:
                // Unknown chunk payloads are safely skipped by the bounded content slice.
                buffer.skipRemaining();
                return null;
        }
    }

    private static <T> T first(MagicaVox.Chunk chunk, Class<T> type) {
        List<MagicaVox.Chunk> entries = chunk.get(type);
        if (entries.isEmpty()) throw new IllegalArgumentException("VOX file is missing " + type.getSimpleName());
        return type.cast(entries.get(0).content);
    }

    private static <T> T optionalFirst(MagicaVox.Chunk chunk, Class<T> type) {
        List<MagicaVox.Chunk> entries = chunk.get(type);
        return entries.isEmpty() ? null : type.cast(entries.get(0).content);
    }

    private static String readString(InputBuffer buffer, int length) {
        byte[] bytes = new byte[length];
        buffer.get(bytes);
        return new String(bytes, StandardCharsets.US_ASCII);
    }
}
