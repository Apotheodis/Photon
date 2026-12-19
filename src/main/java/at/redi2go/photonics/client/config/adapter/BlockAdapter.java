package at.redi2go.photonics.client.config.adapter;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

public final class BlockAdapter extends TypeAdapter<Block> {
    @Override
    public void write(JsonWriter writer, Block block) throws IOException {
        writer.value(toString(block));
    }

    @Override
    public Block read(JsonReader reader) throws IOException {
        try {
            return fromString(reader.nextString());
        } catch (IllegalArgumentException exception) {
            throw new IOException("Unknown block identifier in Photonics config", exception);
        }
    }

    public static String toString(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    public static Block fromString(String value) {
        Identifier identifier = Identifier.parse(value);
        Block block = BuiltInRegistries.BLOCK.getValue(identifier);
        if (block == null) {
            throw new IllegalArgumentException("Unknown block: " + identifier);
        }
        return block;
    }
}
