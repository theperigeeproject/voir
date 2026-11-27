package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;

/**
 * Sends periodic {@code NOOP} heartbeats while connected.
 */
public final class Heartbeat extends LoopRunner {

    public static final int DEFAULT_INTERVAL_MS = 5000;

    private final ViewerConnection connection;

    public Heartbeat(ViewerConnection connection) {
        super("heartbeat", DEFAULT_INTERVAL_MS);
        this.connection = connection;
    }

    @Override
    protected boolean shouldSkip() {
        return !connection.isConnected();
    }

    @Override
    protected void tick() {
        connection.sendNoop();
    }
}
