package pl.perigee.voir.sender;

import pl.perigee.voir.LoopRunner;

/**
 * Sender-side loop runner bound to the shared {@link SenderMemory}.
 *
 * <p>Provides the {@code memory} reference and pauses the loop when
 * {@link SenderMemory#getSkipHarvesting()} is set.</p>
 */
public abstract class SenderLoopRunner extends LoopRunner {

    protected final SenderMemory memory = SenderMemory.getInstance();

    protected SenderLoopRunner(int defaultSleepMs) {
        super(defaultSleepMs);
    }

    protected SenderLoopRunner(String name, int defaultSleepMs) {
        super(name, defaultSleepMs);
    }

    @Override
    protected boolean shouldSkip() {
        return memory.getSkipHarvesting().get();
    }
}
