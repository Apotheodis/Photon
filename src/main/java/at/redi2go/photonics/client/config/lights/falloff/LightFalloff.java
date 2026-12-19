package at.redi2go.photonics.client.config.lights.falloff;

import at.redi2go.photonics.client.config.Variable;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;

public interface LightFalloff {
    Variable.Type<LightFalloff> TYPE = new Variable.Type<>("light_falloff");
    float get();

    final class Adapter extends Variable.Adapter<LightFalloff, FalloffVariable> {
        @Override protected LightFalloff readValue(JsonReader reader) throws IOException { return new Falloff((float) reader.nextDouble()); }
        @Override protected void writeValue(JsonWriter writer, LightFalloff value) throws IOException { writer.value(value.get()); }
        @Override protected FalloffVariable newVariable(String name) { return new FalloffVariable(name); }
    }
}
