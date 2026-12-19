package at.redi2go.photonics.client.config.lights.radius;

import at.redi2go.photonics.client.config.Variable;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;

public interface LightRadius {
    Variable.Type<LightRadius> TYPE = new Variable.Type<>("light_radius");
    float get();

    final class Adapter extends Variable.Adapter<LightRadius, RadiusVariable> {
        @Override protected LightRadius readValue(JsonReader reader) throws IOException { return new Radius((float) reader.nextDouble()); }
        @Override protected void writeValue(JsonWriter writer, LightRadius value) throws IOException { writer.value(value.get()); }
        @Override protected RadiusVariable newVariable(String name) { return new RadiusVariable(name); }
    }
}
