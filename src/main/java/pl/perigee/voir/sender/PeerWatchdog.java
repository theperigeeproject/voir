package pl.perigee.voir.sender;

import pl.perigee.voir.transport.Transport;
import pl.perigee.voir.transport.TransportSource;

/**
 * Closes the connection when the peer has gone silent.
 *
 * <p>{@link Transport#isClosed()} is a <em>local</em> flag: it only turns true
 * once we close the socket ourselves or a write fails. A peer that disappears
 * without a FIN/RST (lid closed, wifi drop, process killed) therefore looks
 * connected forever — and the sender happily blocks writing a frame into a
 * full socket buffer while holding the transmit spinlock. Nothing inside the
 * connection loop can recover from that, so the watchdog runs on its own
 * thread.</p>
 *
 * <p>Closing the transport unblocks the writer (its {@code IOException} is
 * caught, the spinlock is released in a {@code finally}) and re-arms
 * {@code accept()} on a server transport, so a viewer already sitting in the
 * listen backlog gets served without a restart.</p>
 */
public final class PeerWatchdog extends SenderLoopRunner {

    private final TransportSource transportSource;

    /** The peer generation currently being watched. */
    private Transport watched;

    public PeerWatchdog(TransportSource transportSource) {
        super("peer-watchdog", 1000);
        this.transportSource = transportSource;
    }

    @Override
    protected void tick() {
        Transport transport = transportSource.current();
        long now = System.currentTimeMillis();

        if (transport == null || transport.isClosed()) {
            // No peer: keep the baseline fresh so a new peer starts with a full budget.
            watched = null;
            memory.getLastPeerBytesMs().set(now);
            return;
        }

        if (transport != watched) {
            // New peer must not be judged against the previous peer's timestamp.
            watched = transport;
            memory.getLastPeerBytesMs().set(now);
            System.out.println("PeerWatchdog: watching new peer " + transport.remoteAddress());
            return;
        }

        long last = memory.getLastPeerBytesMs().get();
        if (last == 0) {
            memory.getLastPeerBytesMs().set(now);
            return;
        }

        long timeout = Math.max(1, memory.getPeerTimeoutMs().get());
        long silent = now - last;
        if (silent <= timeout) {
            return;
        }

        System.out.println("PeerWatchdog: peer silent for " + silent + "ms (timeout "
                + timeout + "ms) — closing the transport.");
        transport.close();
        watched = null;
        memory.getLastPeerBytesMs().set(0);
    }
}
