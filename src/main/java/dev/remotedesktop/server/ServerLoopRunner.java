package dev.remotedesktop.server;

import dev.remotedesktop.LoopRunner;

/**
 * Server-side loop runner bound to the shared {@link Memory}.
 *
 * <p>Provides the {@code memory} reference and pauses the loop when
 * {@link Memory#getSkipHarvesting()} is set.</p>
 */
public abstract class ServerLoopRunner extends LoopRunner {

    protected final Memory memory = Memory.getInstance();

    protected ServerLoopRunner(int defaultSleepMs) {
        super(defaultSleepMs);
    }

    @Override
    protected boolean shouldSkip() {
        return memory.getSkipHarvesting().get();
    }
}
