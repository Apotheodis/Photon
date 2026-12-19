package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.IrisGpuResourceAllocator;
import at.redi2go.photonics.client.render.IrisMemoryManager;
import at.redi2go.photonics.client.rendering.world.position.PBlockPos;
import at.redi2go.photonics.client.rendering.world.position.PChunkPos;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Client-side sparse world ingestion. Each non-empty 16³ vertical section is
 * represented by one PChunk and fed into the block/light registries.
 */
public final class WorldRegistry implements AutoCloseable {
    private final BlockRegistry blockRegistry;
    private final LightRegistry lightRegistry;
    private final IrisMemoryManager chunkMemoryManager;
    private final int maxChunks;
    private final Map<PChunkPos, PChunk> chunks = new LinkedHashMap<>();

    private volatile Level activeLevel;
    private PBlockPos currentOffset;
    private PBlockPos previousOffset;
    private boolean closed;
    private boolean capacityWarningLogged;

    public WorldRegistry(
        IrisGpuResourceAllocator allocator,
        BlockRegistry blockRegistry,
        LightRegistry lightRegistry,
        int maxChunks
    ) {
        Objects.requireNonNull(allocator, "allocator");
        this.blockRegistry = Objects.requireNonNull(blockRegistry, "blockRegistry");
        this.lightRegistry = Objects.requireNonNull(lightRegistry, "lightRegistry");
        if (maxChunks < 1) throw new IllegalArgumentException("maxChunks must be positive");
        this.maxChunks = maxChunks;
        this.chunkMemoryManager = allocator.createMemoryManager(
            "photonics:chunk_table",
            Math.multiplyExact(maxChunks, PChunk.VOXEL_COUNT * Integer.BYTES)
        );

        ClientChunkEvents.CHUNK_LOAD.register(this::onChunkLoad);
        ClientChunkEvents.CHUNK_UNLOAD.register(this::onChunkUnload);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Level level = client.level;
            if (level == null) {
                if (activeLevel != null) clearWorld();
                return;
            }
            if (activeLevel != null && activeLevel != level) clearWorld();
            if (activeLevel == null) activeLevel = level;
            tick(level);
        });
    }

    public synchronized void onChunkLoad(Level level, LevelChunk chunk) {
        if (closed || level == null || chunk == null) return;
        if (activeLevel != null && activeLevel != level) clearWorld();
        activeLevel = level;

        int chunkX = Math.floorDiv(chunk.getPos().getMinBlockX(), 16);
        int chunkZ = Math.floorDiv(chunk.getPos().getMinBlockZ(), 16);
        int minSection = Math.floorDiv(level.getMinY(), 16);
        LevelChunkSection[] sections = chunk.getSections();

        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            int sectionY = minSection + sectionIndex;
            PChunkPos chunkPos = new PChunkPos(chunkX, sectionY, chunkZ);
            removeSection(chunkPos);
            lightRegistry.onSectionUnload(chunkX, sectionY, chunkZ);

            if (section.hasOnlyAir()) {
                continue;
            }
            if (chunks.size() >= maxChunks) {
                warnCapacity();
                continue;
            }

            PChunk pChunk = new PChunk();
            try {
                pChunk.allocate(chunkMemoryManager.memory());
            } catch (RuntimeException allocationFailure) {
                warnCapacity();
                continue;
            }

            boolean hasVoxelBlocks = false;
            int baseX = chunk.getPos().getMinBlockX();
            int baseZ = chunk.getPos().getMinBlockZ();
            for (int y = 0; y < PChunk.CHUNK_SIZE; y++) {
                for (int z = 0; z < PChunk.CHUNK_SIZE; z++) {
                    for (int x = 0; x < PChunk.CHUNK_SIZE; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.isAir()) continue;

                        BlockPos worldPosition = new BlockPos(
                            baseX + x,
                            sectionY * PChunk.CHUNK_SIZE + y,
                            baseZ + z
                        );
                        lightRegistry.onBlockLoad(level, worldPosition);

                        PBlock block = blockRegistry.getBlock(state);
                        if (block == null) continue;
                        try {
                            blockRegistry.ensureAllocated(block);
                            int skyBrightness = level.getBrightness(LightLayer.SKY, worldPosition);
                            pChunk.set(x, y, z, block, skyBrightness);
                            hasVoxelBlocks = true;
                        } catch (RuntimeException blockFailure) {
                            Photonics.warn(
                                "Skipping block {} at {} during voxel ingestion: {}",
                                state,
                                worldPosition,
                                blockFailure.getMessage()
                            );
                        }
                    }
                }
            }

            if (!hasVoxelBlocks || pChunk.isEmpty()) {
                pChunk.freeBlocks();
                pChunk.free(chunkMemoryManager.memory());
                continue;
            }

            try {
                pChunk.update(chunkMemoryManager.memory());
                chunks.put(chunkPos, pChunk);
            } catch (RuntimeException updateFailure) {
                pChunk.freeBlocks();
                pChunk.free(chunkMemoryManager.memory());
                Photonics.warn(
                    "Could not compile voxel section {}: {}",
                    chunkPos,
                    updateFailure.getMessage()
                );
            }
        }
    }

    public synchronized void onChunkUnload(Level level, LevelChunk chunk) {
        if (closed || chunk == null) return;
        int chunkX = Math.floorDiv(chunk.getPos().getMinBlockX(), 16);
        int chunkZ = Math.floorDiv(chunk.getPos().getMinBlockZ(), 16);
        int minSection = level == null ? 0 : Math.floorDiv(level.getMinY(), 16);
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            int sectionY = minSection + i;
            removeSection(new PChunkPos(chunkX, sectionY, chunkZ));
            lightRegistry.onSectionUnload(chunkX, sectionY, chunkZ);
        }
    }

    /** Called by a future LevelChunk mixin after a single block-state change. */
    public synchronized void onBlockUpdate(Level level, BlockPos position, BlockState newState) {
        if (closed || level == null || position == null || newState == null) return;
        if (activeLevel != null && activeLevel != level) return;

        PChunkPos chunkPos = new PChunkPos(
            Math.floorDiv(position.getX(), 16),
            Math.floorDiv(position.getY(), 16),
            Math.floorDiv(position.getZ(), 16)
        );
        PChunk pChunk = chunks.get(chunkPos);
        PBlock block = newState.isAir() ? null : blockRegistry.getBlock(newState);

        if (pChunk == null && block == null) {
            lightRegistry.onBlockLoad(level, position);
            return;
        }
        if (pChunk == null) {
            if (chunks.size() >= maxChunks) {
                warnCapacity();
                return;
            }
            pChunk = new PChunk();
            try {
                pChunk.allocate(chunkMemoryManager.memory());
            } catch (RuntimeException allocationFailure) {
                warnCapacity();
                return;
            }
            chunks.put(chunkPos, pChunk);
        }

        if (block != null) {
            try {
                blockRegistry.ensureAllocated(block);
            } catch (RuntimeException allocationFailure) {
                Photonics.warn("Could not allocate block {}: {}", newState, allocationFailure.getMessage());
                block = null;
            }
        }

        int skyBrightness = block == null ? -1 : level.getBrightness(LightLayer.SKY, position);
        pChunk.set(
            Math.floorMod(position.getX(), 16),
            Math.floorMod(position.getY(), 16),
            Math.floorMod(position.getZ(), 16),
            block,
            skyBrightness
        );
        lightRegistry.onBlockLoad(level, position);

        if (pChunk.isEmpty()) removeSection(chunkPos);
        else pChunk.update(chunkMemoryManager.memory());
    }

    private synchronized void tick(Level level) {
        if (closed || level == null || activeLevel != level) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        Vec3 camera = client.player.getEyePosition();
        Vector3f cameraPosition = new Vector3f((float) camera.x, (float) camera.y, (float) camera.z);
        PBlockPos nextOffset = calculateOffset(cameraPosition);
        if (currentOffset == null) {
            currentOffset = nextOffset;
            previousOffset = nextOffset;
        } else {
            previousOffset = currentOffset;
            currentOffset = nextOffset;
        }

        lightRegistry.compileRegistry(
            level,
            cameraPosition,
            currentOffset,
            previousOffset,
            this::isChunkEmpty
        );
        blockRegistry.upload();
        chunkMemoryManager.upload();
        lightRegistry.upload();
    }

    private PBlockPos calculateOffset(Vector3f camera) {
        int nodeSize = 8;
        int halfWorld = 256;
        return new PBlockPos(
            Math.floorDiv((int) Math.floor(camera.x) - halfWorld, nodeSize) * nodeSize,
            Math.floorDiv((int) Math.floor(camera.y) - halfWorld, nodeSize) * nodeSize,
            Math.floorDiv((int) Math.floor(camera.z) - halfWorld, nodeSize) * nodeSize
        );
    }

    public synchronized boolean isChunkEmpty(PChunkPos position) {
        return !chunks.containsKey(position);
    }

    public synchronized Map<PChunkPos, PChunk> getChunks() {
        return Map.copyOf(chunks);
    }

    public IrisMemoryManager chunkMemoryManager() {
        return chunkMemoryManager;
    }

    private void removeSection(PChunkPos position) {
        PChunk previous = chunks.remove(position);
        if (previous == null) return;
        previous.freeBlocks();
        previous.free(chunkMemoryManager.memory());
    }

    private void clearWorld() {
        for (Map.Entry<PChunkPos, PChunk> entry : chunks.entrySet()) {
            entry.getValue().freeBlocks();
            entry.getValue().free(chunkMemoryManager.memory());
        }
        chunks.clear();
        lightRegistry.clearTracedLights();
        currentOffset = null;
        previousOffset = null;
        activeLevel = null;
    }

    private void warnCapacity() {
        if (capacityWarningLogged) return;
        capacityWarningLogged = true;
        Photonics.warn(
            "Photonics chunk table reached its {}-section capacity; additional sections are skipped until unload.",
            maxChunks
        );
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        clearWorld();
        closed = true;
        chunkMemoryManager.close();
    }
}
