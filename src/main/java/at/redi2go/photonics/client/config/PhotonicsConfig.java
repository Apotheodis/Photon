package at.redi2go.photonics.client.config;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.config.adapter.BlockAdapter;
import at.redi2go.photonics.client.config.lights.BlockLightInfo;
import at.redi2go.photonics.client.config.lights.LightDefines;
import at.redi2go.photonics.client.config.lights.LightGroup;
import at.redi2go.photonics.client.config.lights.LightList;
import at.redi2go.photonics.client.config.lights.LightsProvider;
import at.redi2go.photonics.client.config.lights.block.LightBlock;
import at.redi2go.photonics.client.config.lights.color.LightColor;
import at.redi2go.photonics.client.config.lights.falloff.LightFalloff;
import at.redi2go.photonics.client.config.lights.intensity.LightIntensity;
import at.redi2go.photonics.client.config.lights.radius.LightRadius;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.world.level.block.Block;

/** Configuration persistence, named-value resolution, and light-list assembly. */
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

    private static volatile PhotonicsConfig instance = new PhotonicsConfig();
    private static volatile LightList lightList = new LightList();
    private static final Set<LightsProvider> LIGHTS_PROVIDERS = new LinkedHashSet<>();
    private static final Set<Observer<?>> OBSERVERS = new LinkedHashSet<>();
    private static LightsProvider shaderPackProvider;

    static {
        LIGHTS_PROVIDERS.add(new LightsProvider() {
            @Override
            public void registerLights(LightList destination) {
                for (LightGroup group : instance.lights.values()) {
                    group.recordLights(instance, destination, instance.raytracedLights, 0);
                }
            }

            @Override public void registerChangeListener(Runnable listener) { }
            @Override public void clearListeners() { }
        });
    }

    @SerializedName("multi_threading_enabled")
    public boolean multiThreadingEnabled = true;

    @SerializedName("enable_voxelized_blocks")
    public boolean enableVoxelizedBlocks = true;

    @SerializedName("voxelized_blocks")
    public Set<Block> voxelizedBlocks = new LinkedHashSet<>();

    @SerializedName("raytraced_lights")
    public Map<Block, Boolean> raytracedLights = new LinkedHashMap<>();

    public LightDefines defines = new LightDefines();
    public LinkedHashMap<String, LightGroup> lights = new LinkedHashMap<>();

    private transient int revision;

    private PhotonicsConfig() {
    }


    public static <T> T fromJson(String json, Class<T> type) {
        return GSON.fromJson(json, type);
    }

    /** The provider the active shader pack registered, or null when none is loaded. */
    public static synchronized LightsProvider getShaderPackProvider() {
        return shaderPackProvider;
    }

    public static synchronized void setShaderPackProvider(LightsProvider provider) {
        if (shaderPackProvider == provider) return;
        if (shaderPackProvider != null) {
            removeLightProvider(shaderPackProvider);
        }
        shaderPackProvider = provider;
        if (provider != null) {
            registerLightProvider(provider);
        }
    }

    public static PhotonicsConfig getInstance() {
        return instance;
    }

    public static synchronized boolean reloadConfig() {
        Path path = Photonics.CONFIG_PATH;
        try {
            Files.createDirectories(path.getParent());
            if (Files.notExists(path)) copyDefaultConfig(path);

            PhotonicsConfig loaded;
            try (BufferedReader reader = Files.newBufferedReader(path)) {
                loaded = GSON.fromJson(reader, PhotonicsConfig.class);
            }
            if (loaded == null) throw new IOException("Configuration root must be a JSON object");

            loaded.normalize();
            loaded.revision = instance.revision + 1;
            loaded.defines.setOwner(loaded);
            instance = loaded;
            onChangedInternal();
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
                temporary, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE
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
                    // Preserve the original save error if cleanup also fails.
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
        if (voxelizedBlocks == null) voxelizedBlocks = new LinkedHashSet<>();
        if (raytracedLights == null) raytracedLights = new LinkedHashMap<>();
        if (defines == null) defines = new LightDefines();
        if (lights == null) lights = new LinkedHashMap<>();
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

    public static LightList getLightList() {
        return lightList;
    }

    public static boolean isVoxelizedBlocksEnabled() {
        return instance.enableVoxelizedBlocks;
    }

    public static void setVoxelizedBlocksEnabled(boolean enabled) {
        instance.enableVoxelizedBlocks = enabled;
    }

    public static Set<Block> getVoxelizedBlocks() {
        return instance.voxelizedBlocks;
    }

    public static boolean isVoxelized(Block block) {
        return instance.voxelizedBlocks.contains(block);
    }

    public static void setVoxelized(Block block, boolean enabled) {
        if (enabled) instance.voxelizedBlocks.add(block);
        else instance.voxelizedBlocks.remove(block);
    }

    public static Map<Block, Boolean> getTracedOverrides() {
        return instance.raytracedLights;
    }

    public static synchronized void registerLightProvider(LightsProvider provider) {
        Objects.requireNonNull(provider, "provider");
        if (LIGHTS_PROVIDERS.add(provider)) {
            provider.registerChangeListener(PhotonicsConfig::onChangedSafe);
            onChanged();
        }
    }

    public static synchronized void removeLightProvider(LightsProvider provider) {
        if (LIGHTS_PROVIDERS.remove(provider)) {
            provider.clearListeners();
            onChanged();
        }
    }

    public static synchronized <T> Observer<T> observe(
        Function<PhotonicsConfig, T> supplier,
        Consumer<T> consumer
    ) {
        Observer<T> observer = new Observer<>(supplier, consumer);
        OBSERVERS.add(observer);
        return observer;
    }

    private static synchronized void removeObserver(Observer<?> observer) {
        OBSERVERS.remove(observer);
    }

    public static synchronized void onChanged() {
        instance.revision++;
        instance.defines.setOwner(instance);
        onChangedInternal();
    }

    private static void onChangedInternal() {
        PhotonicsConfig current = instance;
        LightList rebuilt = new LightList();
        for (LightsProvider provider : LIGHTS_PROVIDERS) {
            try {
                provider.registerLights(rebuilt);
            } catch (Exception exception) {
                Photonics.warn("Could not register lights provider", exception);
            }
        }
        rebuilt.sort();
        lightList = rebuilt;

        for (Observer<?> observer : OBSERVERS) {
            try {
                observer.reload(current);
            } catch (Exception exception) {
                Photonics.warn("Photonics config observer failed", exception);
            }
        }
    }

    private static void onChangedSafe() {
        try {
            onChanged();
        } catch (Exception exception) {
            Photonics.error("Could not apply changed Photonics configuration", exception);
        }
    }

    public static final class Observer<T> implements PhListener {
        private static final Object NO_VALUE = new Object();
        private final Function<PhotonicsConfig, T> supplier;
        private final Consumer<T> consumer;
        private Object previousValue = NO_VALUE;

        private Observer(Function<PhotonicsConfig, T> supplier, Consumer<T> consumer) {
            this.supplier = Objects.requireNonNull(supplier, "supplier");
            this.consumer = Objects.requireNonNull(consumer, "consumer");
        }

        private void reload(PhotonicsConfig config) {
            T next = supplier.apply(config);
            if (previousValue != next) {
                previousValue = next;
                consumer.accept(next);
            }
        }

        @Override
        public void unregister() {
            removeObserver(this);
        }
    }
}
