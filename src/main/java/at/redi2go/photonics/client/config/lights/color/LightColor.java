package at.redi2go.photonics.client.config.lights.color;

import at.redi2go.photonics.client.config.Variable;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import org.joml.Vector3f;

public interface LightColor {
    Variable.Type<LightColor> TYPE = new Variable.Type<>("light_color");
    float SCALAR = 1.0F / 255.0F;

    int red();
    int green();
    int blue();

    default Vector3f toVec3f() {
        return new Vector3f(red() * SCALAR, green() * SCALAR, blue() * SCALAR);
    }

    int toOpaque();
    String toHex();

    final class Adapter extends Variable.StrAdapter<LightColor, ColorVariable> {
        @Override
        protected LightColor fromString(String value) throws IOException {
            if (value.startsWith("#")) {
                try {
                    return RgbColor.fromHex(value);
                } catch (IllegalArgumentException exception) {
                    throw new IOException("Invalid hex light color: " + value, exception);
                }
            }
            try {
                return RgbColor.fromRgbString(value);
            } catch (CommandSyntaxException | IllegalArgumentException exception) {
                throw new IOException("Invalid RGB light color: " + value, exception);
            }
        }

        @Override
        protected String toString(LightColor value) {
            return value.toHex();
        }

        @Override
        protected ColorVariable newVariable(String name) {
            return new ColorVariable(name);
        }
    }
}
