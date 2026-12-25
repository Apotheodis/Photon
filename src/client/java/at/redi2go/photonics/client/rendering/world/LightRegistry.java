package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.config.PhotonicsConfig;
import at.redi2go.photonics.client.config.lights.BlockLightInfo;
import at.redi2go.photonics.client.config.lights.LightList;
import at.redi2go.photonics.client.render.GpuAllocator;
import at.redi2go.photonics.client.render.IrisMemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.SimpleMemoryOwner;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import at.redi2go.photonics.client.rendering.world.position.PBlockPos;
import at.redi2go.photonics.client.rendering.world.position.PChunkPos;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Client-side traced-light collection, GPU record staging, and optional
 * incremental spatial light-bin compilation.
 */
public final class LightRegistry implements AutoCloseable {
    private static final int LIGHT_FLOATS = 12;
    private static final int LIGHT_BYTES = LIGHT_FLOATS * Float.BYTES;

    private final int maxLights;
    private final IrisMemoryManager lightsMemoryManager;
    private final IrisMemoryManager mappingMemoryManager;
    private final SimpleMemoryOwner lightsMemory;
    private final SimpleMemoryOwner mappingMemory;
    private final LightBinner lightBinner;
    private final IrisMemoryManager registryMemoryManager;
    private final SimpleMemoryOwner registryMemory;
    private final Map<Long, LightInstance> tracedLightPositions = new ConcurrentHashMap<>();
    private final PhotonicsConfig.Observer<LightList> lightListObserver;

    private volatile LightList lightList = new LightList();
    private volatile BlockRegistry blockRegistry;
    private volatile LightInstance[] tracedLights = new LightInstance[0];
    private volatile int lightCount;
    private volatile boolean closed;

    public LightRegistry(GpuAllocator allocator, int maxLights) {
        this(allocator, maxLights, null);
    }

    public LightRegistry(
        GpuAllocator allocator,
        int maxLights,
        LightBinningSettings binningSettings
    ) {
        Objects.requireNonNull(allocator, "allocator");
        if (maxLights < 1 || maxLights > Short.MAX_VALUE) {
            throw new IllegalArgumentException("maxLights must be in [1, 32767]");
        }
        this.maxLights = maxLights;
        this.lightsMemoryManager = allocator.createMemoryManager(
            "photonics:light_list",
            Math.addExact(Math.multiplyExact(maxLights, LIGHT_BYTES), Integer.BYTES)
        );
        this.mappingMemoryManager = allocator.createMemoryManager(
            "photonics:light_list_mapping",
            Math.multiplyExact(maxLights, Integer.BYTES)
        );
        this.lightsMemory = new SimpleMemoryOwner(
            lightsMemoryManager.memory(), lightsMemoryManager.memory().getCapacity()
        );
        this.mappingMemory = new SimpleMemoryOwner(
            mappingMemoryManager.memory(), mappingMemoryManager.memory().getCapacity()
        );
        if (binningSettings == null) {
            this.lightBinner = null;
            this.registryMemoryManager = null;
            this.registryMemory = null;
        } else {
            this.lightBinner = new LightBinner(
                maxLights,
                binningSettings.maxLightsPerNode(),
                binningSettings.nodeSize(),
                binningSettings.worldSize()
            );
            int registryBytes = Math.multiplyExact(lightBinner.requiredBufferInts(), Integer.BYTES);
            this.registryMemoryManager = allocator.createMemoryManager("photonics:light_registry", registryBytes);
            this.registryMemory = new SimpleMemoryOwner(
                registryMemoryManager.memory(), registryMemoryManager.memory().getCapacity()
            );
        }
        this.lightListObserver = PhotonicsConfig.observe(
            config -> PhotonicsConfig.getLightList(),
            this::onLightListChanged
        );
        this.lightList = PhotonicsConfig.getLightList();
    }

    public void setBlockRegistry(BlockRegistry blockRegistry) {
        this.blockRegistry = Objects.requireNonNull(blockRegistry, "blockRegistry");
        registerLightBlocks(lightList);
    }

    public void registerBlockState(BlockState state, PBlock block) {
        if (closed || state == null || block == null) return;
        Level level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;

        BlockLightInfo info = lightList.get(state, level);
        if (info == null || info.isTraced()) {
            block.setEmissionColor(new Vector3f());
        } else {
            block.setEmissionColor(info.colorVector());
        }
    }

    private void registerLightBlocks(LightList lights) {
        BlockRegistry registry = blockRegistry;
        if (registry == null) return;
        Level level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return;

        for (Map.Entry<BlockState, PBlock> entry : registry.getBlockSchematicCache().entrySet()) {
            BlockLightInfo info = lights.get(entry.getKey(), level);
            if (info == null || info.isTraced()) {
                entry.getValue().setEmissionColor(new Vector3f());
            } else {
                entry.getValue().setEmissionColor(info.colorVector());
            }
        }
    }

    private void onLightListChanged(LightList next) {
        if (closed) return;
        lightList = Objects.requireNonNull(next, "lightList");
        registerLightBlocks(next);
        refreshTracedLights();
    }

    public void onBlockLoad(Level level, BlockPos position) {
        if (closed || level == null || position == null) return;
        BlockState state = level.getBlockState(position);
        BlockLightInfo info = lightList.get(state, level);
        long key = position.asLong();

        if (info != null && info.isTraced() && !shouldCull(level, position)) {
            Vector3f center = new Vector3f(
                position.getX() + 0.5F,
                position.getY() + 0.5F,
                position.getZ() + 0.5F
            );
            int blockId = BuiltInRegistries.BLOCK.getId(state.getBlock());
            tracedLightPositions.put(key, new LightInstance(blockId, center, info));
        } else {
            tracedLightPositions.remove(key);
        }
    }

    public void onBlockUnload(BlockPos position) {
        if (position != null) tracedLightPositions.remove(position.asLong());
    }

    public void onSectionUnload(int chunkX, int sectionY, int chunkZ) {
        tracedLightPositions.entrySet().removeIf(entry -> {
            BlockPos position = BlockPos.of(entry.getKey());
            return Math.floorDiv(position.getX(), 16) == chunkX
                && Math.floorDiv(position.getY(), 16) == sectionY
                && Math.floorDiv(position.getZ(), 16) == chunkZ;
        });
    }

    public void clearTracedLights() {
        tracedLightPositions.clear();
        tracedLights = new LightInstance[0];
        lightCount = 0;
    }

    private void refreshTracedLights() {
        Level level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) {
            tracedLightPositions.clear();
            return;
        }
        for (long key : tracedLightPositions.keySet()) {
            BlockPos position = BlockPos.of(key);
            if (level.hasChunkAt(position)) onBlockLoad(level, position);
            else tracedLightPositions.remove(key);
        }
    }

    /**
     * Builds the bounded light list and its previous-index mapping. Call this
     * after chunk updates and before uploading on the render thread.
     */
    public synchronized int compileRegistry(Level level, Vector3f cameraPosition) {
        return compileRegistry(
            level,
            cameraPosition,
            new PBlockPos(0, 0, 0),
            new PBlockPos(0, 0, 0),
            chunk -> false
        );
    }

    public synchronized int compileRegistry(
        Level level,
        Vector3f cameraPosition,
        PBlockPos currentOffset,
        PBlockPos previousOffset,
        Predicate<PChunkPos> chunkEmpty
    ) {
        if (closed || level == null) return 0;
        Objects.requireNonNull(cameraPosition, "cameraPosition");
        Objects.requireNonNull(currentOffset, "currentOffset");
        Objects.requireNonNull(previousOffset, "previousOffset");
        Objects.requireNonNull(chunkEmpty, "chunkEmpty");

        tracedLightPositions.entrySet().removeIf(
            entry -> !level.hasChunkAt(BlockPos.of(entry.getKey()))
        );
        List<LightInstance> candidates = new ArrayList<>(tracedLightPositions.values());
        if (candidates.size() > maxLights) {
            candidates.sort(Comparator.comparingDouble(
                (LightInstance light) -> light.type().luminanceFrom(light.position(), cameraPosition)
            ).reversed());
            candidates = new ArrayList<>(candidates.subList(0, maxLights));
        }

        LightInstance[] previous = tracedLights;
        LightInstance[] current = new LightInstance[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) current[i] = candidates.get(i).withIndex(i);

        int[] mapping;
        if (lightBinner != null) {
            mapping = lightBinner.remapLights(previous, current, previousOffset);
            IntBuffer registryOutput = registryMemory.getMemory().getBuffer().asIntBuffer();
            lightBinner.compile(current, currentOffset, previousOffset, chunkEmpty, registryOutput);
            registryMemoryManager.memory().queueUpload(registryMemory);
        } else {
            mapping = createLightMapping(previous, current);
        }

        writeLightRecords(current);
        writeMapping(mapping);
        tracedLights = current;
        lightCount = current.length;
        return lightCount;
    }

    private int[] createLightMapping(LightInstance[] previous, LightInstance[] current) {
        Map<Long, LightInstance> previousByPosition = new ConcurrentHashMap<>();
        for (LightInstance light : previous) previousByPosition.put(light.blockPositionKey(), light);
        int[] mapping = new int[maxLights];
        Arrays.fill(mapping, -1);
        for (int i = 0; i < current.length; i++) {
            LightInstance old = previousByPosition.get(current[i].blockPositionKey());
            if (old != null && old.type() == current[i].type()
                && old.index() >= 0 && old.index() < maxLights) {
                mapping[old.index()] = i;
            }
        }
        return mapping;
    }

    private void writeLightRecords(LightInstance[] lights) {
        FloatBuffer output = lightsMemory.getMemory().getBuffer().asFloatBuffer();
        output.position(0);
        for (LightInstance light : lights) {
            Vector4f[] records = light.type().toVector4Array(light.position(), light.blockId());
            for (Vector4f record : records) {
                output.put(record.x).put(record.y).put(record.z).put(record.w);
            }
        }
        lightsMemoryManager.memory().queueUpload(lightsMemory);
    }

    private void writeMapping(int[] mapping) {
        IntBuffer output = mappingMemory.getMemory().getBuffer().asIntBuffer();
        output.position(0);
        output.put(mapping);
        mappingMemoryManager.memory().queueUpload(mappingMemory);
    }

    public void clearLightMappings() {
        if (closed) return;
        IntBuffer output = mappingMemory.getMemory().getBuffer().asIntBuffer();
        output.position(0);
        for (int i = 0; i < maxLights; i++) output.put(i);
        mappingMemoryManager.memory().queueUpload(mappingMemory);
        if (lightBinner != null) lightBinner.reset();
    }

    public boolean upload() {
        if (closed) return true;
        boolean uploaded = lightsMemoryManager.upload() & mappingMemoryManager.upload();
        if (registryMemoryManager != null) uploaded &= registryMemoryManager.upload();
        return uploaded;
    }

    public boolean isLightBinningEnabled() {
        return lightBinner != null;
    }

    public GpuBuffer lightsBuffer() {
        return lightsMemoryManager.buffer();
    }

    public GpuBuffer mappingBuffer() {
        return mappingMemoryManager.buffer();
    }

    public GpuBuffer registryBuffer() {
        return registryMemoryManager == null ? null : registryMemoryManager.buffer();
    }

    public int totalLights() {
        return tracedLightPositions.size();
    }

    /** Whether the block at this position is currently collected as a traced light. */
    public boolean isCollected(BlockPos position) {
        return tracedLightPositions.containsKey(position.asLong());
    }

    public int lightCount() {
        return lightCount;
    }

    public LightInstance[] tracedLights() {
        return tracedLights.clone();
    }

    public boolean isTraced(BlockState state, Level level) {
        BlockLightInfo info = lightList.get(state, level);
        return info != null && info.isTraced();
    }

    private static BlockPos blockPos(LightInstance light) {
        Vector3f position = light.position();
        return new BlockPos(
            (int) Math.floor(position.x),
            (int) Math.floor(position.y),
            (int) Math.floor(position.z)
        );
    }

    private static boolean shouldCull(Level level, BlockPos blockPos) {
        for (Direction direction : Direction.values()) {
            BlockPos neighborPos = blockPos.relative(direction);
            BlockState neighbor = level.getBlockState(neighborPos);
            if (neighbor.getBlock() != Blocks.LAVA
                && (!neighbor.isSuffocating(level, neighborPos)
                    || !neighbor.isCollisionShapeFullBlock(level, neighborPos))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        lightListObserver.unregister();
        tracedLightPositions.clear();
        tracedLights = new LightInstance[0];
        lightCount = 0;

        MemoryManager lightsManager = lightsMemoryManager.memory();
        MemoryManager mappingManager = mappingMemoryManager.memory();
        lightsMemory.free(lightsManager);
        mappingMemory.free(mappingManager);
        lightsMemoryManager.close();
        mappingMemoryManager.close();
        if (registryMemoryManager != null) {
            registryMemory.free(registryMemoryManager.memory());
            registryMemoryManager.close();
        }
    }
}
