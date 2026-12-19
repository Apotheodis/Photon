package at.redi2go.photonics.client.config;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;

/** A named, lazily resolved reference to a value in the active config. */
public abstract class Variable<T> {
    public static final char VAR_CHAR = '*';
    private final String name;
    private final Type<T> type;
    private int cachedRevision = Integer.MIN_VALUE;
    private T cachedValue;
    private Owner owner;

    protected Variable(String name, Type<T> type) {
        this.name = Objects.requireNonNull(name, "name");
        this.type = Objects.requireNonNull(type, "type");
    }

    public String name() {
        return name;
    }

    public void setOwner(Owner owner) {
        Objects.requireNonNull(owner, "owner");
        if (this.owner != null && this.owner != owner) {
            throw new IllegalStateException("Variable '" + name + "' already has an owner");
        }
        this.owner = owner;
    }

    protected T actual() {
        Owner currentOwner = Objects.requireNonNull(owner, "owner was not assigned for " + name);
        int revision = currentOwner.mod();
        if (cachedRevision == revision && cachedValue != null) {
            return cachedValue;
        }

        Optional<T> resolved = currentOwner.getValue(type, name);
        if (resolved.isEmpty()) {
            throw new IllegalArgumentException("Could not find " + type.name() + " named '" + name + "'");
        }

        cachedRevision = revision;
        cachedValue = resolved.get();
        return cachedValue;
    }

    @Override
    public boolean equals(Object other) {
        if (other == this) return true;
        if (other instanceof Variable<?> variable) {
            return getClass() == variable.getClass() && name.equals(variable.name);
        }
        return actual().equals(other);
    }

    @Override
    public int hashCode() {
        return actual().hashCode();
    }

    @Override
    public String toString() {
        return "*" + name;
    }

    public interface Owner {
        int mod();
        <T> Optional<T> getValue(Type<T> type, String name);
    }

    public record Type<T>(String name) {
        public Type {
            Objects.requireNonNull(name, "name");
        }
    }

    public abstract static class Adapter<T, V extends Variable<? extends T>> extends TypeAdapter<T> {
        protected abstract T readValue(JsonReader reader) throws IOException;
        protected abstract void writeValue(JsonWriter writer, T value) throws IOException;
        protected abstract V newVariable(String name) throws IOException;

        protected T fromString(String value) throws IOException {
            throw new IOException("Cannot read a value from string: " + value);
        }

        @Override
        public T read(JsonReader reader) throws IOException {
            if (reader.peek() == JsonToken.NULL) {
                reader.nextNull();
                return null;
            }
            if (reader.peek() == JsonToken.STRING) {
                String value = reader.nextString();
                if (!value.isEmpty() && value.charAt(0) == VAR_CHAR) {
                    return (T) newVariable(value.substring(1));
                }
                return fromString(value);
            }
            return readValue(reader);
        }

        @Override
        public void write(JsonWriter writer, T value) throws IOException {
            if (value instanceof Variable<?> variable) {
                writer.value(VAR_CHAR + variable.name());
            } else if (value == null) {
                writer.nullValue();
            } else {
                writeValue(writer, value);
            }
        }
    }

    public abstract static class StrAdapter<T, V extends Variable<? extends T>> extends Adapter<T, V> {
        protected abstract T fromString(String value) throws IOException;
        protected abstract String toString(T value) throws IOException;

        @Override
        protected T readValue(JsonReader reader) throws IOException {
            return fromString(reader.nextString());
        }

        @Override
        protected void writeValue(JsonWriter writer, T value) throws IOException {
            writer.value(toString(value));
        }
    }
}
