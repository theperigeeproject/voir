package dev.remotedesktop;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Abstract endless-loop runner.
 *
 * <p>Runs a {@code while(true)} loop, invoking {@link #tick()} each iteration
 * and sleeping {@link #sleepMs} between ticks. The loop can be paused via
 * {@link #shouldSkip()}, in which case it runs dry. Call {@link #stop()} to
 * terminate the loop.</p>
 */
public abstract class LoopRunner {

    /** Sleep duration between ticks, in milliseconds. */
    protected final AtomicInteger sleepMs;

    /** When false, the loop terminates. */
    private final AtomicBoolean running = new AtomicBoolean(true);

    protected LoopRunner(int defaultSleepMs) {
        this.sleepMs = new AtomicInteger(defaultSleepMs);
    }

    /** Runs the loop. Blocks until {@link #stop()} is called or the thread is interrupted. */
    public final void run() {
        while (running.get()) {
            if (shouldSkip()) {
                sleep();
                continue;
            }

            try {
                tick();
            } catch (Exception e) {
                handleException(e);
            }

            sleep();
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

    /** Handles an exception thrown by {@link #tick()}. */
    protected void handleException(Exception e) {
        e.printStackTrace();
    }

    public AtomicInteger getSleepMs() {
        return sleepMs;
    }

    private void sleep() {
        try {
            Thread.sleep(sleepMs.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
