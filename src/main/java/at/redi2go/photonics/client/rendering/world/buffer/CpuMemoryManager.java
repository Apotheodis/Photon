package at.redi2go.photonics.client.rendering.world.buffer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Backend-neutral CPU staging arena. GPU upload is delegated to a backend
 * adapter, while allocation, reuse, and upload ordering remain deterministic.
 */
public final class CpuMemoryManager implements MemoryManager {
    private final ByteBuffer storage;
    private final int baseOffset;
    private final int capacity;
    private final MemoryUploader uploader;
    private final Object ownerToken = new Object();
    private final Set<MemoryRegion> allocated =
        Collections.newSetFromMap(new IdentityHashMap<>());
    private final ConcurrentLinkedQueue<MemoryRegion> reusable = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedDeque<MemoryOwner> uploadQueue;
    private final CpuMemoryManager root;
    private final CpuMemoryManager parent;
    private final MemoryRegion parentRegion;

    private int index;
    private int uploadBatchSize = Integer.MAX_VALUE;
    private boolean closed;

    public CpuMemoryManager(int byteCapacity, MemoryUploader uploader) {
        if (byteCapacity <= 0) throw new IllegalArgumentException("Arena capacity must be positive");
        this.storage = ByteBuffer.allocateDirect(byteCapacity).order(ByteOrder.nativeOrder());
        this.baseOffset = 0;
        this.capacity = byteCapacity;
        this.uploader = uploader == null ? MemoryUploader.NO_OP : uploader;
        this.uploadQueue = new ConcurrentLinkedDeque<>();
        this.root = this;
        this.parent = null;
        this.parentRegion = null;
    }

    public CpuMemoryManager(int byteCapacity) {
        this(byteCapacity, MemoryUploader.NO_OP);
    }

    private CpuMemoryManager(
        CpuMemoryManager parent,
        MemoryRegion parentRegion
    ) {
        this.storage = parent.storage;
        this.baseOffset = parentRegion.begin;
        this.capacity = parentRegion.size();
        this.uploader = parent.uploader;
        this.uploadQueue = null;
        this.root = parent.root;
        this.parent = parent;
        this.parentRegion = parentRegion;
    }

    @Override
    public synchronized MemoryRegion allocate(int byteSize) {
        ensureOpen();
        if (byteSize <= 0) throw new IllegalArgumentException("Allocation size must be positive");

        Iterator<MemoryRegion> iterator = reusable.iterator();
        while (iterator.hasNext()) {
            MemoryRegion region = iterator.next();
            if (region.size() == byteSize) {
                iterator.remove();
                region.allocated = true;
                allocated.add(region);
                return region;
            }
        }

        int begin = Math.addExact(baseOffset, index);
        int end = Math.addExact(begin, byteSize);
        if (end > baseOffset + capacity) {
            throw new OutOfMemoryError("Could not allocate " + byteSize + " bytes from arena capacity " + capacity);
        }

        ByteBuffer view = storage.duplicate().order(storage.order());
        view.position(begin).limit(end);
        MemoryRegion region = new MemoryRegion(view.slice().order(storage.order()), begin, end, ownerToken);
        index = Math.addExact(index, byteSize);
        allocated.add(region);
        return region;
    }

    @Override
    public synchronized MemoryManager allocateRegion(int byteSize) {
        ensureOpen();
        MemoryRegion region = allocate(byteSize);
        return new CpuMemoryManager(this, region);
    }

    @Override
    public boolean upload() {
        if (this != root) return root.upload();
        int processed = 0;
        while (processed < uploadBatchSize) {
            MemoryOwner owner = uploadQueue.pollFirst();
            if (owner == null) break;
            try {
                synchronized (owner) {
                    MemoryRegion region = owner.getMemory();
                    if (region != null && region.allocated) {
                        ByteBuffer data = region.getBuffer();
                        data.position(0);
                        data.limit(region.size());
                        uploader.upload(region.begin, data.asReadOnlyBuffer());
                        owner.afterUpload();
                    }
                }
            } catch (RuntimeException | Error failure) {
                uploadQueue.addFirst(owner);
                throw failure;
            }
            processed++;
        }
        return uploadQueue.isEmpty();
    }

    @Override
    public void queueUpload(MemoryOwner owner) {
        if (this != root) {
            root.queueUpload(owner);
            return;
        }
        if (owner == null) throw new NullPointerException("owner");
        uploadQueue.addLast(owner);
    }

    @Override
    public void queueUploadPriority(MemoryOwner owner) {
        if (this != root) {
            root.queueUploadPriority(owner);
            return;
        }
        if (owner == null) throw new NullPointerException("owner");
        uploadQueue.addFirst(owner);
    }

    @Override
    public synchronized void free(MemoryRegion region) {
        ensureOpen();
        if (region == null || region.ownerToken != ownerToken) {
            throw new IllegalArgumentException("Memory region belongs to a different arena");
        }
        if (!region.allocated || !allocated.remove(region)) {
            throw new IllegalStateException("Memory region is already free or not allocated by this arena");
        }
        region.allocated = false;
        reusable.add(region);
    }

    public synchronized void setUploadBatchSize(int uploadBatchSize) {
        if (uploadBatchSize < 1) throw new IllegalArgumentException("Upload batch size must be positive");
        this.uploadBatchSize = uploadBatchSize;
    }

    public int pendingUploadCount() {
        return root.uploadQueue.size();
    }

    @Override
    public synchronized int getCapacity() {
        return capacity;
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        if (!allocated.isEmpty()) {
            throw new IllegalStateException("Cannot close memory arena with " + allocated.size() + " live allocations");
        }
        closed = true;
        reusable.clear();
        if (parent != null) {
            parent.free(parentRegion);
        } else {
            uploadQueue.clear();
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Memory arena is closed");
    }
}
