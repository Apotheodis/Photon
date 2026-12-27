package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.render.GpuAllocator;
import at.redi2go.photonics.client.render.IrisMemoryManager;
import at.redi2go.photonics.client.render.VoxelChecksum;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryRegion;
import at.redi2go.photonics.client.rendering.world.buffer.SectionGridOwner;
import at.redi2go.photonics.client.rendering.world.position.PBlockPos;
import at.redi2go.photonics.client.rendering.world.position.PChunkPos;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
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
    private static final int BACKLOG_CHUNKS_PER_TICK = 4;
    private static final int MAX_CHECKED_SECTIONS = 256;

    private record Column(int x, int z) {
    }

    /** Word offsets of live sections in the chunk table, with the checksum of what was uploaded. */
    public record UploadedSections(int[] wordOffsets, VoxelChecksum checksum) {
    }

    private final BlockRegistry blockRegistry;
    private final LightRegistry lightRegistry;
    private final IrisMemoryManager chunkMemoryManager;
    /** Section lookup: chunk coordinate to its word offset in the chunk table. */
    private final IrisMemoryManager sectionGridManager;
    private final SectionGridOwner sectionGrid;
    private static final int SECTION_GRID_WIDTH = 64;
    private static final int SECTION_GRID_HEIGHT = 64;
    private static final int SECTION_GRID_DEPTH = 64;

    private final int maxChunks;
    private final Map<PChunkPos, PChunk> chunks = new LinkedHashMap<>();

    /** Columns that were already loaded when this registry started, nearest first. */
    private final Deque<Column> backlog = new ArrayDeque<>();
    private final Set<Column> ingestedColumns = new HashSet<>();

    private volatile Level activeLevel;
    private PBlockPos currentOffset;
    private PBlockPos previousOffset;
    private boolean closed;
    private boolean capacityWarningLogged;

    public WorldRegistry(
        GpuAllocator allocator,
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
        this.sectionGridManager = allocator.createMemoryManager(
            "photonics:section_grid",
            SECTION_GRID_WIDTH * SECTION_GRID_HEIGHT * SECTION_GRID_DEPTH * Integer.BYTES
        );
        this.sectionGrid = new SectionGridOwner(
            sectionGridManager.memory(),
            SECTION_GRID_WIDTH,
            SECTION_GRID_HEIGHT,
            SECTION_GRID_DEPTH
        );
    }

    /**
     * Forwards Fabric's events to whichever registry is current. Registered once:
     * Fabric listeners cannot be removed, and a registry lives only as long as
     * one renderer generation.
     */
    public static void installEventForwarding(Supplier<WorldRegistry> current) {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            WorldRegistry registry = current.get();
            if (registry == null) return;
            try {
                registry.onChunkLoad(level, chunk);
            } catch (RuntimeException exception) {
                Photonics.warn("Skipping a chunk after a load event", exception);
            }
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            WorldRegistry registry = current.get();
            if (registry != null) registry.onChunkUnload(level, chunk);
        });
    }

    public void onClientTick(Minecraft client) {
        Level level = client.level;
        if (activeLevel != null && activeLevel != level) clearWorld();
        if (activeLevel == null) activeLevel = level;
        tick(level);
    }

    public synchronized void onChunkLoad(Level level, LevelChunk chunk) {
        if (closed || level == null || chunk == null) return;
        if (activeLevel != null && activeLevel != level) clearWorld();
        activeLevel = level;

        int chunkX = Math.floorDiv(chunk.getPos().getMinBlockX(), 16);
        int chunkZ = Math.floorDiv(chunk.getPos().getMinBlockZ(), 16);
        int minSection = Math.floorDiv(level.getMinY(), 16);
        LevelChunkSection[] sections = chunk.getSections();
        ingestedColumns.add(new Column(chunkX, chunkZ));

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
                            blockRegistry.voxelizeFromShape(level, worldPosition, state, block);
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
        ingestedColumns.remove(new Column(chunkX, chunkZ));
        int minSection = level == null ? 0 : Math.floorDiv(level.getMinY(), 16);
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            int sectionY = minSection + i;
            removeSection(new PChunkPos(chunkX, sectionY, chunkZ));
            lightRegistry.onSectionUnload(chunkX, sectionY, chunkZ);
        }
    }

    /** Called by LevelChunkBlockUpdateMixin after a single block-state change. */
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
            queueLoadedChunks(client);
        } else {
            previousOffset = currentOffset;
            currentOffset = nextOffset;
        }

        ingestBacklog(level);

        lightRegistry.compileRegistry(
            level,
            cameraPosition,
            currentOffset,
            previousOffset,
            this::isChunkEmpty
        );
        rebuildSectionGrid();
        blockRegistry.upload();
        chunkMemoryManager.upload();
        lightRegistry.upload();
    }

    /**
     * Chunks that arrived before this registry existed never fire a load event
     * for it: the first ones of a world, and all of them after a pack reload.
     */
    private void queueLoadedChunks(Minecraft client) {
        backlog.clear();
        int radius = Math.min(4, client.options.getEffectiveRenderDistance());
        int centerX = Math.floorDiv(client.player.getBlockX(), 16);
        int centerZ = Math.floorDiv(client.player.getBlockZ(), 16);
        List<Column> columns = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) columns.add(new Column(x, z));
        }
        columns.sort(Comparator.comparingInt(column -> column.x * column.x + column.z * column.z));
        for (Column column : columns) backlog.add(new Column(centerX + column.x, centerZ + column.z));
    }

    private void ingestBacklog(Level level) {
        int ingested = 0;
        while (ingested < BACKLOG_CHUNKS_PER_TICK && !backlog.isEmpty()) {
            Column column = backlog.poll();
            if (ingestedColumns.contains(column)) continue;
            LevelChunk chunk = level.getChunkSource().getChunkNow(column.x, column.z);
            if (chunk == null) continue;
            try {
                onChunkLoad(level, chunk);
            } catch (RuntimeException exception) {
                // One bad chunk must not take the render thread down; the chunk
                // load event will retry it when it is next loaded.
                Photonics.warn("Skipping chunk {} while ingesting the world backlog", column, exception);
            }
            ingested++;
        }
    }

    /** Queues every registered chunk region for upload and drains the queue once. */
    public void queueAndUploadChunks() {
        if (closed) return;
        for (PChunk chunk : chunks.values()) {
            chunkMemoryManager.memory().queueUpload(chunk);
        }
        chunkMemoryManager.upload();
    }

    /** A sample of live sections, or null while there are none or some still await upload. */
    public synchronized UploadedSections uploadedSections() {
        if (closed || chunks.isEmpty() || chunkMemoryManager.hasPendingUploads()) return null;
        int[] offsets = new int[Math.min(chunks.size(), MAX_CHECKED_SECTIONS)];
        VoxelChecksum checksum = VoxelChecksum.EMPTY;
        int index = 0;
        for (PChunk chunk : chunks.values()) {
            if (index == offsets.length) break;
            MemoryRegion region = chunk.getMemory();
            offsets[index++] = region.begin / Integer.BYTES;
            var staged = region.getBuffer().duplicate().order(ByteOrder.nativeOrder());
            staged.clear();
            checksum = checksum.addSection(staged.asIntBuffer());
        }
        return new UploadedSections(offsets, checksum);
    }

    /** CPU voxels of the first uploaded section (4096 words) at the given word offset, or null. */
    public int[] firstSectionWords(int wordOffset) {
        if (closed) return null;
        for (PChunk chunk : chunks.values()) {
            MemoryRegion region = chunk.getMemory();
            if (region.begin / Integer.BYTES != wordOffset) continue;
            var buf = region.getBuffer();
            buf.clear();
            int[] out = new int[4096];
            for (int i = 0; i < 4096 && buf.remaining() >= Integer.BYTES; i++) out[i] = buf.getInt();
            return out;
        }
        return null;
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

    private void rebuildSectionGrid() {
        for (int y = 0; y < SECTION_GRID_HEIGHT; y++) {
            for (int x = 0; x < SECTION_GRID_WIDTH; x++) {
                for (int z = 0; z < SECTION_GRID_DEPTH; z++) sectionGrid.set(x, y, z, 0);
            }
        }
        for (Map.Entry<PChunkPos, PChunk> entry : chunks.entrySet()) {
            PChunkPos pos = entry.getKey();
            int cx = pos.x + SECTION_GRID_WIDTH / 2;
            int cy = pos.y + SECTION_GRID_HEIGHT / 2;
            int cz = pos.z + SECTION_GRID_DEPTH / 2;
            if (cx < 0 || cy < 0 || cz < 0 || cx >= SECTION_GRID_WIDTH
                || cy >= SECTION_GRID_HEIGHT || cz >= SECTION_GRID_DEPTH) continue;
            MemoryRegion region = entry.getValue().getMemory();
            if (region == null) continue;
            sectionGrid.set(cx, cy, cz, (int) (region.begin / Integer.BYTES));
        }
        sectionGrid.update(chunkMemoryManager.memory());
    }

    /** Section lookup grid: one word per chunk cell, zero when the cell is empty. */
    public IrisMemoryManager sectionGridManager() {
        return sectionGridManager;
    }

    public SectionGridOwner sectionGrid() {
        return sectionGrid;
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
        backlog.clear();
        ingestedColumns.clear();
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
        sectionGrid.free(sectionGridManager.memory());
        if (closed) return;
        clearWorld();
        closed = true;
        chunkMemoryManager.close();
    }
}
