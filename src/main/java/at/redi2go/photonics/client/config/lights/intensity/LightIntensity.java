package at.redi2go.photonics.client.config.lights.intensity;

import at.redi2go.photonics.client.config.Variable;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;

public interface LightIntensity {
    Variable.Type<LightIntensity> TYPE = new Variable.Type<>("light_intensity");
    float get();

    final class Adapter extends Variable.Adapter<LightIntensity, IntensityVariable> {
        @Override protected LightIntensity readValue(JsonReader reader) throws IOException { return new Intensity((float) reader.nextDouble()); }
        @Override protected void writeValue(JsonWriter writer, LightIntensity value) throws IOException { writer.value(value.get()); }
        @Override protected IntensityVariable newVariable(String name) { return new IntensityVariable(name); }
    }
}
