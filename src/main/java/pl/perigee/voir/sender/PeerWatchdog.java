package pl.perigee.voir.sender;

import pl.perigee.voir.LivenessWatch;
import pl.perigee.voir.transport.TransportSource;

/**
 * Sender-side liveness: closes the connection when the viewer stops sending
 * heartbeats.
 *
 * <p>The viewer NOOPs every few seconds, so silence means the peer is gone even
 * though {@link pl.perigee.voir.transport.Transport#isClosed()} still says
 * otherwise. Closing the transport unblocks the writer (its {@code IOException}
 * is caught, the transmit spinlock is released in a {@code finally}) and re-arms
 * {@code accept()}, so a viewer already sitting in the listen backlog gets
 * served without a restart.</p>
 */
public final class PeerWatchdog extends SenderLoopRunner {

    private final LivenessWatch watch;

    public PeerWatchdog(TransportSource transportSource) {
        super("peer-watchdog", 1000);
        this.watch = new LivenessWatch("PeerWatchdog", transportSource,
                () -> memory.getLastPeerBytesMs().get(),
                v -> memory.getLastPeerBytesMs().set(v),
                () -> memory.getPeerTimeoutMs().get());
    }

    @Override
    protected void tick() {
        watch.check();
    }

    /** Whether a peer is currently being watched. */
    public boolean isWatchingPeer() {
        return watch.isWatchingPeer();
    }
}
