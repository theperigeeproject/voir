package dev.remotedesktop.host;

import dev.remotedesktop.LoopRunner;

/**
 * Host-side loop runner bound to the shared {@link HostMemory}.
 *
 * <p>Provides the {@code memory} reference and pauses the loop when
 * {@link HostMemory#getSkipHarvesting()} is set.</p>
 */
public abstract class HostLoopRunner extends LoopRunner {

    protected final HostMemory memory = HostMemory.getInstance();

    protected HostLoopRunner(int defaultSleepMs) {
        super(defaultSleepMs);
    }

    @Override
    protected boolean shouldSkip() {
        return memory.getSkipHarvesting().get();
    }
}
