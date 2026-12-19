package at.redi2go.photonics.client.config.lights.color;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

public record RgbColor(int packedColor) implements LightColor {
    public RgbColor(int red, int green, int blue) {
        this((red & 255) << 16 | (green & 255) << 8 | (blue & 255));
    }

    @Override public int red() { return packedColor >>> 16 & 255; }
    @Override public int green() { return packedColor >>> 8 & 255; }
    @Override public int blue() { return packedColor & 255; }
    @Override public int toOpaque() { return packedColor & 0xFFFFFF; }

    @Override
    public String toHex() {
        return String.format("#%06x", toOpaque());
    }

    public static RgbColor fromHex(String value) {
        if (value == null || value.length() != 7 || value.charAt(0) != '#') {
            throw new IllegalArgumentException("Expected a color in #RRGGBB format");
        }
        return new RgbColor(Integer.parseInt(value.substring(1), 16));
    }

    public static RgbColor fromRgbString(String value) throws CommandSyntaxException {
        StringReader reader = new StringReader(value);
        reader.expect('r');
        reader.expect('g');
        reader.expect('b');
        reader.expect('(');
        float red = readChannel(reader);
        reader.expect(',');
        reader.skipWhitespace();
        float green = readChannel(reader);
        reader.expect(',');
        reader.skipWhitespace();
        float blue = readChannel(reader);
        reader.skipWhitespace();
        reader.expect(')');
        reader.skipWhitespace();
        if (reader.canRead()) {
            throw new IllegalArgumentException("Unexpected trailing RGB color input");
        }
        return new RgbColor(Math.round(red * 255), Math.round(green * 255), Math.round(blue * 255));
    }

    private static float readChannel(StringReader reader) throws CommandSyntaxException {
        float value = reader.readFloat();
        if (!Float.isFinite(value) || value < 0.0F || value > 1.0F) {
            throw new IllegalArgumentException("RGB channels must be between 0 and 1: " + value);
        }
        return value;
    }
}
