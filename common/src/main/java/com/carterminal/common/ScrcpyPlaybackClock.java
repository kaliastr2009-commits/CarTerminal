package com.carterminal.common;

/**
 * Maps the phone's Scrcpy presentation timestamps onto the TEYES monotonic clock.
 * Video and audio timestamps share the same source clock; the first observed packet anchors playback.
 */
public final class ScrcpyPlaybackClock {
    private long sourceAnchorUs = Long.MIN_VALUE;
    private long localAnchorNs;

    public synchronized long toLocalNanoTime(long presentationTimeUs) {
        if (sourceAnchorUs == Long.MIN_VALUE) {
            sourceAnchorUs = presentationTimeUs;
            localAnchorNs = System.nanoTime();
        }
        return localAnchorNs + (presentationTimeUs - sourceAnchorUs) * 1000L;
    }

    public void await(long presentationTimeUs, BooleanSupplier active) throws InterruptedException {
        long deadline = toLocalNanoTime(presentationTimeUs);
        while (active.getAsBoolean()) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) return;
            long millis = remaining / 1_000_000L;
            int nanos = (int) (remaining % 1_000_000L);
            Thread.sleep(millis, nanos);
        }
    }

    public interface BooleanSupplier {
        boolean getAsBoolean();
    }
}
