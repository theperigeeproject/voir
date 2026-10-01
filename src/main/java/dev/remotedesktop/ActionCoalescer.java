package dev.remotedesktop;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coalesces repeated {@link #fire()} calls so that {@link #action()} runs at
 * most once at a time, and at most once more after the current run finishes.
 *
 * <p>If {@code fire()} is called while an action is running, it only marks
 * {@code calledAgain}; when the running action completes, it re-fires once on
 * a new thread. This collapses bursts of calls (e.g. mouse-move events) into
 * a single trailing execution.</p>
 */
public abstract class ActionCoalescer {

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean calledAgain = new AtomicBoolean(false);

    /** The actual work to perform, invoked at most once per coalesced burst. */
    protected abstract void action();

    /** Requests execution, coalescing if one is already in flight. */
    public void fire() {
        // Guard: if already running, just flag a re-run.
        if (!running.compareAndSet(false, true)) {
            calledAgain.set(true);
            return;
        }

        try {
            action();
        } finally {
            running.set(false);
        }

        // Recall: if another call arrived during the run, re-fire once.
        if (calledAgain.getAndSet(false)) {
            new Thread(this::fire).start();
        }
    }
}
