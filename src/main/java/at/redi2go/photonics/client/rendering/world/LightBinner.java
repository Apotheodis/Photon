package at.redi2go.photonics.client.rendering.world;

import at.redi2go.photonics.client.rendering.world.position.LightNodePos;
import at.redi2go.photonics.client.rendering.world.position.PBlockPos;
import at.redi2go.photonics.client.rendering.world.position.PChunkPos;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import org.joml.Vector3f;

/**
 * Incremental spatial light bins. A high bit in each CPU node count marks a
 * clean, reusable node; changed-light regions have that bit cleared.
 */
public final class LightBinner {
    private final int maxLights;
    private final int maxLightsPerNode;
    private final int nodeSize;
    private final int worldSize;
    private final int nodeCount;
    private final int[] mapping;
    private final short[] newLightIndices;
    private short[] regions;
    private short[] previousRegions;

    public LightBinner(int maxLights, int maxLightsPerNode, int nodeSize, int worldSize) {
        if (maxLights < 1 || maxLights > Short.MAX_VALUE) {
            throw new IllegalArgumentException("maxLights must be in [1, 32767]");
        }
        if (maxLightsPerNode < 1 || maxLightsPerNode > Short.MAX_VALUE) {
            throw new IllegalArgumentException("maxLightsPerNode must be in [1, 32767]");
        }
        if (nodeSize < 1 || 16 % nodeSize != 0 || worldSize < nodeSize || worldSize % nodeSize != 0) {
            throw new IllegalArgumentException("nodeSize must divide 16 and worldSize must be a multiple of nodeSize");
        }
        this.maxLights = maxLights;
        this.maxLightsPerNode = maxLightsPerNode;
        this.nodeSize = nodeSize;
        this.worldSize = worldSize;
        this.nodeCount = worldSize / nodeSize;
        int regionLength = Math.multiplyExact(
            Math.multiplyExact(Math.multiplyExact(nodeCount, nodeCount), nodeCount),
            1 + maxLightsPerNode
        );
        this.regions = new short[regionLength];
        this.previousRegions = new short[regionLength];
        this.newLightIndices = new short[maxLights];
        this.mapping = new int[maxLights];
        reset();
    }

    public int requiredBufferInts() {
        return regions.length;
    }

    public int nodeCount() {
        return nodeCount;
    }

    public int[] remapLights(
        LightInstance[] previous,
        LightInstance[] current,
        PBlockPos previousOffset
    ) {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(previousOffset, "previousOffset");
        if (previous.length > maxLights || current.length > maxLights) {
            throw new IllegalArgumentException("Light list exceeds configured maximum");
        }

        Arrays.fill(mapping, -1);
        Arrays.fill(newLightIndices, (short) -1);
        Map<Long, LightInstance> currentByPosition = new HashMap<>(Math.max(16, current.length * 2));
        for (LightInstance newLight : current) {
            currentByPosition.put(newLight.blockPositionKey(), newLight);
        }

        Map<Long, LightInstance> previousByPosition = new HashMap<>(Math.max(16, previous.length * 2));
        Map<Long, Integer> previousIndices = new HashMap<>(Math.max(16, previous.length * 2));
        for (LightInstance oldLight : previous) {
            long key = oldLight.blockPositionKey();
            previousByPosition.put(key, oldLight);
            previousIndices.put(key, oldLight.index());
        }

        for (int i = 0; i < current.length; i++) current[i].setIndex(i);

        for (Map.Entry<Long, LightInstance> entry : previousByPosition.entrySet()) {
            long key = entry.getKey();
            LightInstance oldLight = entry.getValue();
            LightInstance newLight = currentByPosition.get(key);
            int oldIndex = previousIndices.get(key);
            if (newLight != null && oldLight.type() == newLight.type()
                && oldIndex >= 0 && oldIndex < maxLights) {
                mapping[oldIndex] = newLight.index();
                newLightIndices[oldIndex] = (short) newLight.index();
            } else {
                float radius = oldLight.type().radiusInBlocks();
                if (newLight != null) radius = Math.max(radius, newLight.type().radiusInBlocks());
                markDirtyRegions(blockPosition(oldLight), radius, previousOffset);
            }
        }

        for (LightInstance newLight : current) {
            LightInstance oldLight = previousByPosition.get(newLight.blockPositionKey());
            if (oldLight == null || oldLight.type() != newLight.type()) {
                float radius = newLight.type().radiusInBlocks();
                if (oldLight != null) radius = Math.max(radius, oldLight.type().radiusInBlocks());
                markDirtyRegions(blockPosition(newLight), radius, previousOffset);
            }
        }
        return mapping.clone();
    }

    public void markDirtyRegions(PBlockPos position, float radiusInBlocks, PBlockPos previousOffset) {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(previousOffset, "previousOffset");
        if (!Float.isFinite(radiusInBlocks) || radiusInBlocks < 0.0F) {
            throw new IllegalArgumentException("Light radius must be finite and non-negative");
        }

        int radius = Math.min(nodeCount, (int) Math.ceil(radiusInBlocks / nodeSize));
        LightNodePos start = position.toLightPos(nodeSize, previousOffset);
        LightNodePos end = new LightNodePos(start);
        start.sub(radius);
        end.add(radius);

        for (int x = start.x; x <= end.x; x++) {
            for (int y = start.y; y <= end.y; y++) {
                for (int z = start.z; z <= end.z; z++) {
                    int index = toLightIndex(x, y, z);
                    if (index >= 0) regions[index] = (short) (regions[index] & 0x7FFF);
                }
            }
        }
    }

    public void compile(
        LightInstance[] lights,
        PBlockPos currentOffset,
        PBlockPos previousOffset,
        Predicate<PChunkPos> chunkEmpty,
        IntBuffer output
    ) {
        Objects.requireNonNull(lights, "lights");
        Objects.requireNonNull(currentOffset, "currentOffset");
        Objects.requireNonNull(previousOffset, "previousOffset");
        Objects.requireNonNull(chunkEmpty, "chunkEmpty");
        Objects.requireNonNull(output, "output");
        if (lights.length > maxLights) throw new IllegalArgumentException("Light list exceeds configured maximum");
        for (int i = 0; i < lights.length; i++) lights[i].setIndex(i);
        if (output.capacity() < regions.length) {
            throw new IllegalArgumentException("Registry output buffer is too small");
        }

        short[] swap = previousRegions;
        previousRegions = regions;
        regions = swap;
        Arrays.fill(regions, (short) 0);

        for (int x = 0; x < nodeCount; x++) {
            for (int y = 0; y < nodeCount; y++) {
                for (int z = 0; z < nodeCount; z++) {
                    LightNodePos node = new LightNodePos(x, y, z);
                    int currentIndex = toLightIndex(node);
                    PBlockPos blockPosition = node.toBlockPos(nodeSize, currentOffset);
                    if (chunkEmpty.test(blockPosition.toChunkPos())) {
                        output.put(currentIndex, 0);
                        regions[currentIndex] = 0;
                        continue;
                    }
                    compileNode(node, blockPosition, previousOffset, lights, output);
                }
            }
        }
    }

    private void compileNode(
        LightNodePos node,
        PBlockPos blockPosition,
        PBlockPos previousOffset,
        LightInstance[] lights,
        IntBuffer output
    ) {
        int currentIndex = toLightIndex(node);
        LightNodePos previousNode = blockPosition.toLightPos(nodeSize, previousOffset);
        int previousIndex = toLightIndex(previousNode);

        if (previousIndex >= 0) {
            short previousCount = previousRegions[previousIndex];
            if ((previousCount & 0x8000) != 0) {
                int length = previousCount & 0x7FFF;
                if (length <= maxLightsPerNode
                    && canReuseNode(previousIndex, length)) {
                    output.put(currentIndex, length);
                    regions[currentIndex] = previousCount;
                    for (int i = 1; i <= length; i++) {
                        int oldLightIndex = previousRegions[previousIndex + i] & 0xFFFF;
                        int newLightIndex = newLightIndices[oldLightIndex];
                        output.put(currentIndex + i, newLightIndex);
                        regions[currentIndex + i] = (short) newLightIndex;
                    }
                    return;
                }
            }
        }

        Vector3f center = new Vector3f(
            blockPosition.x + nodeSize * 0.5F,
            blockPosition.y + nodeSize * 0.5F,
            blockPosition.z + nodeSize * 0.5F
        );
        Comparator<LightInstance> comparator = Comparator
            .comparingDouble((LightInstance light) ->
                light.type().luminanceFrom(light.position(), center))
            .thenComparing(Comparator.comparingInt(LightInstance::index).reversed());
        PriorityQueue<LightInstance> sorted = new PriorityQueue<>(comparator);

        for (LightInstance light : lights) {
            float luminance = light.type().luminanceFrom(light.position(), center);
            if (luminance <= 0.001F) continue;
            if (sorted.size() < maxLightsPerNode) {
                sorted.add(light);
            } else if (comparator.compare(light, sorted.peek()) > 0) {
                sorted.poll();
                sorted.add(light);
            }
        }

        int length = sorted.size();
        output.put(currentIndex, length);
        regions[currentIndex] = (short) (length | 0x8000);
        for (int offset = length; offset > 0; offset--) {
            LightInstance light = sorted.remove();
            output.put(currentIndex + offset, light.index());
            regions[currentIndex + offset] = (short) light.index();
        }
    }

    private boolean canReuseNode(int previousIndex, int length) {
        if (previousIndex + length >= previousRegions.length) return false;
        for (int i = 1; i <= length; i++) {
            int oldLightIndex = previousRegions[previousIndex + i] & 0xFFFF;
            if (oldLightIndex >= newLightIndices.length || newLightIndices[oldLightIndex] < 0) return false;
        }
        return true;
    }

    private int toLightIndex(LightNodePos position) {
        return toLightIndex(position.x, position.y, position.z);
    }

    private int toLightIndex(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= nodeCount || y >= nodeCount || z >= nodeCount) return -1;
        return (1 + maxLightsPerNode) * (y * nodeCount * nodeCount + z * nodeCount + x);
    }

    private static PBlockPos blockPosition(LightInstance light) {
        Vector3f position = light.position();
        return new PBlockPos(
            (int) Math.floor(position.x),
            (int) Math.floor(position.y),
            (int) Math.floor(position.z)
        );
    }

    public short[] currentRegions() {
        return regions.clone();
    }

    public short[] previousRegions() {
        return previousRegions.clone();
    }

    public void reset() {
        Arrays.fill(regions, (short) 0);
        Arrays.fill(previousRegions, (short) 0);
        Arrays.fill(newLightIndices, (short) -1);
        Arrays.fill(mapping, -1);
    }
}
