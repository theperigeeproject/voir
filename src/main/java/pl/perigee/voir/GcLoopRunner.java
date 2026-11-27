package pl.perigee.voir;

/**
 * Periodically requests a garbage collection to bound heap growth from the
 * short-lived allocations on the hot paths (full-screen captures, per-tile
 * images, encoded buffers).
 *
 * <p>{@link System#gc()} is only a hint, but on the default collectors it
 * triggers a collection that reclaims the churn before it accumulates into a
 * large, latency-spiking GC.</p>
 */
public final class GcLoopRunner extends LoopRunner {

    public GcLoopRunner(int intervalMs) {
        super("gc", intervalMs);
    }

    @Override
    protected void tick() {
        System.gc();
    }
}
