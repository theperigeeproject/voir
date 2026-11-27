package pl.perigee.voir;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Abstract endless-loop runner.
 *
 * <p>Runs a {@code while(true)} loop, invoking {@link #tick()} each iteration
 * and sleeping {@link #sleepMs} between ticks. The loop can be paused via
 * {@link #shouldSkip()}, in which case it runs dry. Call {@link #stop()} to
 * terminate the loop.</p>
 *
 * <p>Every runner carries a name and self-registers, so a live process can be
 * asked what its loops are doing (see {@link #healthSnapshot()} and
 * {@link Diagnostics}). It catches {@link Throwable}, not just
 * {@link Exception}: a failing tick must never silently kill a loop thread.</p>
 */
public abstract class LoopRunner {

    /** Every constructed runner, in registration order (for diagnostics). */
    private static final List<LoopRunner> REGISTRY = new CopyOnWriteArrayList<>();

    /** Sleep duration between ticks, in milliseconds. */
    protected final AtomicInteger sleepMs;

    /** When false, the loop terminates. */
    private final AtomicBoolean running = new AtomicBoolean(true);

    private final String name;

    private final AtomicLong iterations = new AtomicLong();
    private final AtomicLong errors = new AtomicLong();
    private final AtomicLong lastTickMs = new AtomicLong();
    private final AtomicLong lastErrorAt = new AtomicLong();

    /** First line of the last error, for the debug report. */
    private volatile String lastError;

    /** Thread currently running the loop, or null between runs. */
    private volatile Thread thread;

    protected LoopRunner(int defaultSleepMs) {
        this(null, defaultSleepMs);
    }

    protected LoopRunner(String name, int defaultSleepMs) {
        this.sleepMs = new AtomicInteger(defaultSleepMs);
        String resolved = name;
        if (resolved == null || resolved.isBlank()) {
            resolved = getClass().getSimpleName();
        }
        this.name = (resolved == null || resolved.isBlank()) ? "loop" : resolved;
        REGISTRY.add(this);
    }

    /** Runs the loop. Blocks until {@link #stop()} is called or the thread is interrupted. */
    public final void run() {
        thread = Thread.currentThread();
        try {
            while (running.get()) {
                if (shouldSkip()) {
                    sleep();
                    continue;
                }

                long started = System.nanoTime();
                try {
                    tick();
                } catch (Throwable t) {
                    handleException(t);
                } finally {
                    lastTickMs.set((System.nanoTime() - started) / 1_000_000L);
                    iterations.incrementAndGet();
                }

                sleep();
            }
        } finally {
            thread = null;
        }
    }

    /** Requests the loop to terminate after the current iteration. */
    public void stop() {
        running.set(false);
    }

    /** Whether the current iteration should be skipped (loop runs dry). */
    protected boolean shouldSkip() {
        return false;
    }

    /** The actual work performed on each iteration. */
    protected abstract void tick();

    /**
     * Handles anything thrown by {@link #tick()}. The loop keeps running;
     * a loop that dies quietly is exactly the failure mode this guards against.
     */
    protected void handleException(Throwable t) {
        errors.incrementAndGet();
        lastErrorAt.set(System.currentTimeMillis());
        String message = t.getClass().getSimpleName()
                + (t.getMessage() != null ? ": " + t.getMessage() : "");
        lastError = message;
        System.err.println("[" + name + "] tick failed: " + message);
        t.printStackTrace();
    }

    public AtomicInteger getSleepMs() {
        return sleepMs;
    }

    public String getName() {
        return name;
    }

    /** A snapshot of this runner's liveness and health counters. */
    public Health health() {
        Thread t = thread;
        return new Health(name, running.get() && t != null && t.isAlive(),
                iterations.get(), errors.get(), lastTickMs.get(), lastErrorAt.get(), lastError);
    }

    /** Health snapshots of every runner in registration order. */
    public static List<Health> healthSnapshot() {
        return REGISTRY.stream().map(LoopRunner::health).toList();
    }

    /** Test hook: forget every registered runner so snapshots are deterministic. */
    public static void resetHealthRegistry() {
        REGISTRY.clear();
    }

    private void sleep() {
        try {
            Thread.sleep(sleepMs.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * One loop's health as seen from outside.
     *
     * @param alive       the loop thread is currently inside {@link #run()}
     * @param iterations  completed ticks
     * @param errors      ticks that threw
     * @param lastTickMs  duration of the last tick
     * @param lastErrorAt wall-clock millis of the last error (0 = never)
     * @param lastError   first line of the last error, or null
     */
    public record Health(String name, boolean alive, long iterations, long errors,
                         long lastTickMs, long lastErrorAt, String lastError) {
    }
}
