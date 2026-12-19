package at.redi2go.photonics.client.config;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.config.adapter.BlockAdapter;
import at.redi2go.photonics.client.config.lights.LightDefines;
import at.redi2go.photonics.client.config.lights.block.LightBlock;
import at.redi2go.photonics.client.config.lights.color.LightColor;
import at.redi2go.photonics.client.config.lights.falloff.LightFalloff;
import at.redi2go.photonics.client.config.lights.intensity.LightIntensity;
import at.redi2go.photonics.client.config.lights.radius.LightRadius;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.annotations.SerializedName;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.level.block.Block;

/**
 * Persistent configuration foundation for the Minecraft 26.3 port.
 *
 * <p>Named color, intensity, radius, and falloff definitions are decoded into
 * typed values. Hierarchical light groups remain structured JSON until their
 * block-state predicate semantics have been migrated.</p>
 */
public final class PhotonicsConfig implements Variable.Owner {
    private static final Gson GSON = new GsonBuilder()
        .registerTypeAdapter(LightColor.class, new LightColor.Adapter())
        .registerTypeAdapter(LightIntensity.class, new LightIntensity.Adapter())
        .registerTypeAdapter(LightRadius.class, new LightRadius.Adapter())
        .registerTypeAdapter(LightFalloff.class, new LightFalloff.Adapter())
        .registerTypeAdapter(LightBlock.class, new LightBlock.Adapter())
        .registerTypeAdapter(Block.class, new BlockAdapter())
        .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .setPrettyPrinting()
        .disableHtmlEscaping()
        .create();

    private static volatile PhotonicsConfig instance = defaults();

    @SerializedName("multi_threading_enabled")
    public boolean multiThreadingEnabled = true;

    @SerializedName("enable_voxelized_blocks")
    public boolean enableVoxelizedBlocks = true;

    @SerializedName("voxelized_blocks")
    public Set<String> voxelizedBlocks = new LinkedHashSet<>();

    @SerializedName("raytraced_lights")
    public Map<String, Boolean> raytracedLights = new LinkedHashMap<>();

    /** Named color/intensity/radius/falloff definitions from the original schema. */
    public LightDefines defines = new LightDefines();

    /** Hierarchical block-light definitions; preserved losslessly during this phase. */
    public com.google.gson.JsonObject lights = new com.google.gson.JsonObject();

    private transient int revision;

    private PhotonicsConfig() {
    }

    private static PhotonicsConfig defaults() {
        return new PhotonicsConfig();
    }

    public static PhotonicsConfig getInstance() {
        return instance;
    }

    public static synchronized boolean reloadConfig() {
        Path path = Photonics.CONFIG_PATH;
        try {
            Files.createDirectories(path.getParent());
            if (Files.notExists(path)) {
                copyDefaultConfig(path);
            }

            try (BufferedReader reader = Files.newBufferedReader(path)) {
                PhotonicsConfig loaded = GSON.fromJson(reader, PhotonicsConfig.class);
                if (loaded == null) {
                    throw new IOException("Configuration root must be a JSON object");
                }
                loaded.normalize();
                loaded.revision = instance.revision + 1;
                loaded.defines.setOwner(loaded);
                instance = loaded;
            }

            Photonics.info("Loaded Photonics configuration from {}", path);
            return true;
        } catch (Exception exception) {
            Photonics.error("Could not load Photonics configuration; keeping the last valid settings.", exception);
            return false;
        }
    }

    public static synchronized void save() {
        Path path = Photonics.CONFIG_PATH;
        Path temporary = null;
        try {
            Files.createDirectories(path.getParent());
            temporary = Files.createTempFile(path.getParent(), "photonics-", ".json.tmp");
            try (var writer = Files.newBufferedWriter(
                temporary,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
            )) {
                GSON.toJson(instance, writer);
            }

            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            Photonics.info("Saved Photonics configuration to {}", path);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save Photonics configuration", exception);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // The primary save result is more useful than a cleanup failure.
                }
            }
        }
    }

    private static void copyDefaultConfig(Path destination) throws IOException {
        try (InputStream input = Photonics.class.getClassLoader()
            .getResourceAsStream(Photonics.DEFAULT_CONFIG_PATH)) {
            if (input == null) {
                Files.writeString(destination, """
                    {
                      "multi_threading_enabled": true,
                      "enable_voxelized_blocks": true,
                      "voxelized_blocks": [],
                      "raytraced_lights": {},
                      "defines": {},
                      "lights": {}
                    }
                    """, StandardOpenOption.CREATE_NEW);
            } else {
                Files.copy(input, destination);
            }
        }
    }

    private void normalize() {
        if (voxelizedBlocks == null) {
            voxelizedBlocks = new LinkedHashSet<>();
        }
        if (raytracedLights == null) {
            raytracedLights = new LinkedHashMap<>();
        }
        if (defines == null) {
            defines = new LightDefines();
        }
        if (lights == null) {
            lights = new com.google.gson.JsonObject();
        }
    }

    @Override
    public int mod() {
        return revision;
    }

    @Override
    public <T> Optional<T> getValue(Variable.Type<T> type, String name) {
        return defines.getValue(type, name);
    }

    public static boolean isMultiThreadingEnabled() {
        return instance.multiThreadingEnabled;
    }

    public static void setMultiThreadingEnabled(boolean enabled) {
        instance.multiThreadingEnabled = enabled;
    }

    public static boolean isVoxelizedBlocksEnabled() {
        return instance.enableVoxelizedBlocks;
    }

    public static void setVoxelizedBlocksEnabled(boolean enabled) {
        instance.enableVoxelizedBlocks = enabled;
    }

    public static Set<String> getVoxelizedBlocks() {
        return instance.voxelizedBlocks;
    }

    public static Map<String, Boolean> getTracedOverrides() {
        return instance.raytracedLights;
    }
}
