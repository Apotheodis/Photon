package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.magicavoxel.VoxReader;
import at.redi2go.photonics.client.rendering.schematics.AirEntry;
import at.redi2go.photonics.client.rendering.schematics.Schematic;
import at.redi2go.photonics.client.Photonics;
import at.redi2go.photonics.client.mixin.BlockShapeAccessorMixin;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryManager;
import at.redi2go.photonics.client.rendering.world.buffer.MemoryRegion;
import at.redi2go.photonics.client.rendering.world.position.PBlockPos;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.joml.Vector3f;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Client-side block-state to compiled PBlock cache. Custom VOX resources are
 * supported; dynamic vanilla model voxelization remains a separate compiler.
 */
public final class BlockRegistry implements AutoCloseable {
    public static final Schematic EMPTY_BLOCK = new Schematic(16, 16, 16);
    private static final String RESOURCE_PREFIX = "schematics/";

    private final MemoryManager memoryManager;
    private final MemoryRegion reservedSlot;
    private final Map<BlockState, PBlock> blockSchematicCache = new ConcurrentHashMap<>();
    private final BiConsumer<BlockState, PBlock> registrationListener;
    private final boolean voxelizeVanillaRendered;
    private final AtomicLong reloadGeneration = new AtomicLong();
    private volatile boolean closed;

    public BlockRegistry(MemoryManager memoryManager) {
        this(memoryManager, (state, block) -> { }, false);
    }

    public BlockRegistry(
        MemoryManager memoryManager,
        BiConsumer<BlockState, PBlock> registrationListener,
        boolean voxelizeVanillaRendered
    ) {
        this.memoryManager = Objects.requireNonNull(memoryManager, "memoryManager");
        this.registrationListener = Objects.requireNonNull(registrationListener, "registrationListener");
        this.voxelizeVanillaRendered = voxelizeVanillaRendered;
        this.reservedSlot = memoryManager.allocate(PBlock.BYTE_SIZE);
        PBlock.numAllocated = 0;

        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
            new SimpleSynchronousResourceReloadListener() {
                @Override
                public Identifier getFabricId() {
                    return Identifier.withDefaultNamespace("photonics/block_models");
                }

                @Override
                public void onResourceManagerReload(ResourceManager resourceManager) {
                    reloadBlockModels(resourceManager);
                }
            }
        );
    }

    public void freeUnused() {
        for (Map.Entry<BlockState, PBlock> entry : blockSchematicCache.entrySet()) {
            PBlock block = entry.getValue();
            if (!block.isUsed() && block.isAllocated()) {
                synchronized (block) {
                    if (!block.isUsed() && block.isAllocated()) {
                        block.free(memoryManager);
                        blockSchematicCache.remove(entry.getKey(), block);
                    }
                }
            }
        }
    }

    public void ensureAllocated(PBlock block) {
        Objects.requireNonNull(block, "block");
        synchronized (block) {
            if (closed) throw new IllegalStateException("Block registry is closed");
            if (block.isAllocated()) {
                if (block.needsUpdate()) block.update(memoryManager);
                return;
            }

            if (PBlock.numAllocated >= 8191) freeUnused();
            if (PBlock.numAllocated >= 8191) {
                throw new IllegalStateException("Photonics block table is full; no unused block slots can be reclaimed");
            }
            block.allocate(memoryManager);
            block.update(memoryManager);
        }
    }

    public boolean upload() {
        if (closed) return true;
        for (PBlock block : blockSchematicCache.values()) {
            if (block.needsUpdate() && block.isAllocated()) {
                synchronized (block) {
                    if (block.needsUpdate() && block.isAllocated()) block.update(memoryManager);
                }
            }
        }
        return memoryManager.upload();
    }

    public PBlock getBlock(PBlockPos position) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return null;

        BlockState state;
        try {
            state = level.getBlockState(new BlockPos(position.x, position.y, position.z));
        } catch (RuntimeException ignored) {
            state = Blocks.AIR.defaultBlockState();
        }
        return getBlock(state);
    }

    public PBlock getBlock(BlockState requestedState) {
        if (closed) return null;
        BlockState state = cleanUpBlockState(requestedState, voxelizeVanillaRendered);
        if (state == null) return null;

        PBlock cached = blockSchematicCache.get(state);
        if (cached != null) return cached;

        PBlock created = new PBlock(BuiltInRegistries.BLOCK.getId(state.getBlock()), () -> EMPTY_BLOCK);
        PBlock existing = blockSchematicCache.putIfAbsent(state, created);
        PBlock block = existing == null ? created : existing;
        if (existing == null) {
            registrationListener.accept(state, block);
            loadAndApplySchematic(state, block, Minecraft.getInstance().getResourceManager(), reloadGeneration.get());
        }
        return block;
    }

    private final Object2ObjectMap<PBlock, Schematic> voxelizedSchematics = new Object2ObjectOpenHashMap<>();

    /**
     * Fills the block's schematic from its collision shape when the port ships no
     * voxel model for it. The result is cached per block so every chunk that uses
     * the block reuses the same geometry.
     */
    public synchronized boolean voxelizeFromShape(Level level, BlockPos pos, BlockState state, PBlock block) {
        if (block == null || closed) return false;
        Schematic existing = block.getCompiledSchematic();
        if (existing != null && !isEmptySchematic(existing)) return true;

        Schematic cached = voxelizedSchematics.get(block);
        if (cached != null) {
            block.setCompiledSchematicSupplier(() -> cached);
            return !isEmptySchematic(cached);
        }

        VoxelShape shape;
        try {
            shape = ((BlockShapeAccessorMixin) state.getBlock()).photonics$collisionShape(
                state, level, pos, CollisionContext.empty()
            );
        } catch (RuntimeException failure) {
            Photonics.warn("Cannot read the collision shape of {} at {}: {}", state, pos, failure.getMessage());
            return false;
        }
        if (shape == null || shape.isEmpty()) return false;

        int blockIndex = block.getIndex();
        Schematic voxelized = new Schematic(16, 16, 16);
        voxelized.reset();
        for (AABB box : shape.toAabbs()) {
            int x0 = Math.max(0, (int) Math.floor(box.minX * 16.0));
            int x1 = Math.min(15, (int) Math.ceil(box.maxX * 16.0) - 1);
            int y0 = Math.max(0, (int) Math.floor(box.minY * 16.0));
            int y1 = Math.min(15, (int) Math.ceil(box.maxY * 16.0) - 1);
            int z0 = Math.max(0, (int) Math.floor(box.minZ * 16.0));
            int z1 = Math.min(15, (int) Math.ceil(box.maxZ * 16.0) - 1);
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    for (int x = x0; x <= x1; x++) {
                        voxelized.setEntry(x, y, z, blockIndex);
                    }
                }
            }
        }
        voxelized.initialize();
        voxelizedSchematics.put(block, voxelized);
        block.setCompiledSchematicSupplier(() -> voxelized);
        return !isEmptySchematic(voxelized);
    }

    private static boolean isEmptySchematic(Schematic schematic) {
        for (int entry : schematic.getData()) {
            if (!AirEntry.isAirEntry(entry)) return false;
        }
        return true;
    }

    public void reloadBlockModels(ResourceManager resourceManager) {
        if (closed) return;
        long generation = reloadGeneration.incrementAndGet();
        for (Map.Entry<BlockState, PBlock> entry : blockSchematicCache.entrySet()) {
            loadAndApplySchematic(entry.getKey(), entry.getValue(), resourceManager, generation);
        }
    }

    private void loadAndApplySchematic(
        BlockState state,
        PBlock block,
        ResourceManager resourceManager,
        long generation
    ) {
        Schematic schematic = loadSchematicFromDisk(state, resourceManager, false);
        if (schematic == null) {
            block.setCompiledSchematicSupplier(() -> EMPTY_BLOCK);
            return;
        }

        try {
            schematic.initialize();
            CompletableFuture<Void> optimized = schematic.optimizeThreaded();
            optimized.thenRun(() -> {
                if (!closed && reloadGeneration.get() == generation) {
                    block.setCompiledSchematicSupplier(() -> schematic);
                }
            }).exceptionally(failure -> {
                if (!closed && reloadGeneration.get() == generation) {
                    block.setCompiledSchematicSupplier(() -> EMPTY_BLOCK);
                }
                return null;
            });
        } catch (RuntimeException failure) {
            block.setCompiledSchematicSupplier(() -> EMPTY_BLOCK);
        }
    }

    public Map<BlockState, PBlock> getBlockSchematicCache() {
        return Map.copyOf(blockSchematicCache);
    }

    public static String encodeBlockState(BlockState blockState) {
        return BlockStateKeyCodec.encode(blockState);
    }

    public static BlockState decodeBlockState(String encodedBlockState) {
        return BlockStateKeyCodec.decode(encodedBlockState);
    }

    public static Consumer<Vector3f> decodeTransformation(String encodedTransformation) {
        String[] parts = encodedTransformation == null ? new String[0] : encodedTransformation.trim().split("\\s+");
        if (parts.length != 3) return vector -> { };

        int[] indices = new int[3];
        int[] signs = new int[3];
        int[] offsets = new int[3];
        boolean[] used = new boolean[3];

        try {
            for (int i = 0; i < 3; i++) {
                int value = Integer.parseInt(parts[i]);
                int axis = Math.abs(value) - 1;
                if (axis < 0 || axis > 2 || used[axis] || value == 0) return vector -> { };
                used[axis] = true;
                indices[i] = axis;
                signs[i] = value < 0 ? -1 : 1;
                offsets[i] = value < 0 ? 15 : 0;
            }
        } catch (NumberFormatException invalid) {
            return vector -> { };
        }

        return vector -> vector.set(
            offsets[0] + signs[0] * vector.get(indices[0]),
            offsets[1] + signs[1] * vector.get(indices[1]),
            offsets[2] + signs[2] * vector.get(indices[2])
        );
    }

    public static String encodeTransformation(int[] baseHash, int[] targetHash) {
        if (baseHash == null || targetHash == null || baseHash.length != 3 || targetHash.length != 3) {
            throw new IllegalArgumentException("Rotation hashes must contain three axes");
        }
        StringBuilder encoded = new StringBuilder();
        boolean[] used = new boolean[3];
        for (int targetAxis : targetHash) {
            boolean matched = false;
            for (int baseAxis = 0; baseAxis < 3; baseAxis++) {
                if (!used[baseAxis] && Math.abs(baseHash[baseAxis]) == Math.abs(targetAxis)) {
                    int sign = baseHash[baseAxis] == targetAxis ? 1 : -1;
                    encoded.append(sign * (baseAxis + 1)).append(' ');
                    used[baseAxis] = true;
                    matched = true;
                    break;
                }
            }
            if (!matched) return "1 2 3";
        }
        return encoded.toString().trim();
    }

    public static BlockState cleanUpBlockState(BlockState blockState, boolean voxelizeVanillaRendered) {
        return BlockStateKeyCodec.cleanUp(blockState, voxelizeVanillaRendered);
    }

    private static Schematic loadSchematicFromDisk(
        BlockState blockState,
        ResourceManager resourceManager,
        boolean aliased
    ) {
        if (!aliased) {
            Optional<Resource> alias = resourceManager.getResource(
                Identifier.withDefaultNamespace(RESOURCE_PREFIX + encodeBlockState(blockState) + ".alias")
            );
            if (alias.isPresent()) {
                try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(alias.get().open(), StandardCharsets.UTF_8)
                )) {
                    String baseStateName = reader.readLine();
                    String transformation = reader.readLine();
                    BlockState baseState = decodeBlockState(baseStateName);
                    if (baseState != null && transformation != null) {
                        Schematic base = loadSchematicFromDisk(baseState, resourceManager, true);
                        if (base != null) return base.transform(decodeTransformation(transformation));
                    }
                } catch (IOException | RuntimeException ignored) {
                    // Invalid aliases are treated as a cache miss; the direct VOX file is tried next.
                }
            }
        }

        Optional<Resource> resource = resourceManager.getResource(
            Identifier.withDefaultNamespace(RESOURCE_PREFIX + encodeBlockState(blockState) + ".vox")
        );
        if (resource.isEmpty()) return null;

        try (var stream = resource.get().open()) {
            Schematic schematic = VoxReader.readToSchematic(stream);
            if (schematic.getWidth() == 16 && schematic.getHeight() == 16 && schematic.getDepth() == 16) {
                return schematic;
            }
        } catch (IOException | RuntimeException ignored) {
            // A malformed or incompatible VOX resource falls back to EMPTY_BLOCK.
        }
        return null;
    }

    @Override
    public void close() {
        if (closed) return;
        for (PBlock block : blockSchematicCache.values()) {
            if (block.isUsed()) {
                throw new IllegalStateException("Cannot close BlockRegistry while chunk references remain");
            }
        }

        closed = true;
        reloadGeneration.incrementAndGet();
        for (PBlock block : blockSchematicCache.values()) {
            if (block.isAllocated()) block.free(memoryManager);
        }
        blockSchematicCache.clear();
        memoryManager.free(reservedSlot);
        memoryManager.close();
    }

    static {
        Arrays.fill(EMPTY_BLOCK.getData(), AirEntry.toAirEntry(0, 0, 0, 16, 16, 16));
        EMPTY_BLOCK.setState(Schematic.OPTIMIZED);
    }
}
