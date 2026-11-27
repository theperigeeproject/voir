package pl.perigee.voir.viewer;

import pl.perigee.voir.LivenessWatch;
import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.transport.TransportSource;

/**
 * Viewer-side liveness: closes the connection when the host stops answering
 * heartbeats.
 *
 * <p>Same failure mode as the sender's {@link pl.perigee.voir.sender.PeerWatchdog}:
 * a host that vanished without a FIN/RST still looks connected, and the viewer
 * sits on a frozen picture forever. The twist is that a <em>healthy</em> host is
 * silent while the screen is still (no dirty tiles, cursor dedup), so byte
 * inactivity alone is not a signal — the host answers every {@code NOOP} with a
 * {@code PONG}, and that periodic reply is what this watches.</p>
 *
 * <p>Runs on its own thread: the thread it rescues may be blocked mid-write.</p>
 */
public final class HostWatchdog extends LoopRunner {

    private final ViewerMemory memory = ViewerMemory.getInstance();
    private final LivenessWatch watch;

    public HostWatchdog(TransportSource transportSource) {
        super("host-watchdog", 1000);
        this.watch = new LivenessWatch("HostWatchdog", transportSource,
                () -> memory.getLastPeerBytesMs().get(),
                v -> memory.getLastPeerBytesMs().set(v),
                () -> memory.getPeerTimeoutMs().get());
    }

    @Override
    protected void tick() {
        watch.check();
    }

    /** Whether a host is currently being watched. */
    public boolean isWatchingPeer() {
        return watch.isWatchingPeer();
    }
}
