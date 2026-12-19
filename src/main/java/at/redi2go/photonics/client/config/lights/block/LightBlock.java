package at.redi2go.photonics.client.config.lights.block;

import at.redi2go.photonics.client.config.Variable;
import at.redi2go.photonics.client.config.lights.predicate.LightPredicate;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.util.List;

public interface LightBlock {
    Variable.Type<LightBlock> TYPE = new Variable.Type<>("light_block");

    List<LightPredicate> listPredicates() throws CommandSyntaxException;

    final class Adapter extends TypeAdapter<LightBlock> {
        public static final String PRIORITY_NAME = "priority";
        public static final String VALUE_NAME = "value";

        @Override
        public void write(JsonWriter writer, LightBlock value) throws IOException {
            if (value instanceof DefaultLightBlock block) {
                writer.value(block.value());
            } else if (value instanceof LightBlockWithPriority block) {
                writer.beginObject();
                writer.name(PRIORITY_NAME).value(block.priority());
                writer.name(VALUE_NAME).value(block.value());
                writer.endObject();
            } else if (value instanceof LightBlockVariable variable) {
                writer.value("*" + variable.name());
            } else {
                writer.nullValue();
            }
        }

        @Override
        public LightBlock read(JsonReader reader) throws IOException {
            if (reader.peek() == JsonToken.STRING) {
                String value = reader.nextString();
                return value.startsWith("*")
                    ? new LightBlockVariable(value.substring(1), Integer.MIN_VALUE)
                    : new DefaultLightBlock(value);
            }

            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                throw new IOException("Expected a block selector string or object");
            }

            reader.beginObject();
            String value = null;
            int priority = Integer.MIN_VALUE;
            while (reader.hasNext() && reader.peek() != JsonToken.END_OBJECT) {
                String name = reader.nextName();
                switch (name) {
                    case PRIORITY_NAME -> priority = reader.nextInt();
                    case VALUE_NAME -> value = reader.nextString();
                    default -> throw new IOException("Unexpected block selector property: " + name);
                }
            }
            reader.endObject();
            if (value == null) throw new IOException("Missing block selector value");
            return value.startsWith("*")
                ? new LightBlockVariable(value.substring(1), priority)
                : new LightBlockWithPriority(value, priority);
        }
    }
}
