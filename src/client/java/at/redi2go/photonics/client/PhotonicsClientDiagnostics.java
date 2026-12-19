package at.redi2go.photonics.client;

import java.util.concurrent.atomic.AtomicLong;

/** Runtime counters exposed to the in-client regression suite. */
public final class PhotonicsClientDiagnostics {
    private static final AtomicLong BLOCK_UPDATE_MIXIN_CALLS = new AtomicLong();

    private PhotonicsClientDiagnostics() {
    }

    public static void recordBlockUpdateMixinCall() {
        BLOCK_UPDATE_MIXIN_CALLS.incrementAndGet();
    }

    public static long blockUpdateMixinCalls() {
        return BLOCK_UPDATE_MIXIN_CALLS.get();
    }
}
