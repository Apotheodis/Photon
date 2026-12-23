package at.redi2go.photonics.client.render;

import java.nio.IntBuffer;

/** Order-independent voxel summary computed identically on the CPU and in voxel_checksum.comp. */
public record VoxelChecksum(int occupied, int hash) {
    public static final VoxelChecksum EMPTY = new VoxelChecksum(0, 0);

    /** Adds one section. Each voxel is weighted by its index so misplaced data changes the hash. */
    public VoxelChecksum addSection(IntBuffer voxels) {
        int nextOccupied = occupied;
        int nextHash = hash;
        for (int i = 0; i < voxels.remaining(); i++) {
            int voxel = voxels.get(voxels.position() + i);
            if (voxel == 0) continue;
            nextOccupied++;
            nextHash += voxel * (2 * i + 1);
        }
        return new VoxelChecksum(nextOccupied, nextHash);
    }
}
