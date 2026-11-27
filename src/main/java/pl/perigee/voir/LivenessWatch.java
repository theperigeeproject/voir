package pl.perigee.voir;

import pl.perigee.voir.transport.Transport;
import pl.perigee.voir.transport.TransportSource;
import java.util.function.IntSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * Shared liveness check for both roles: closes a transport whose peer has gone
 * silent for too long.
 *
 * <p>{@link Transport#isClosed()} is a <em>local</em> flag — it only turns true
 * once we close the socket ourselves or a write fails. A peer that disappears
 * without a FIN/RST (lid closed, wifi drop, process killed) therefore looks
 * connected forever, and the writing thread blocks inside a full socket buffer.
 * Nothing on that thread can rescue itself, so the caller runs this on a
 * separate thread.</p>
 *
 * <p>The sender watches viewer heartbeats, the viewer watches the host's
 * {@code PONG} replies — in both directions the peer is contractually expected
 * to speak periodically, so silence is a real signal rather than idle time.</p>
 */
public final class LivenessWatch {

    private final String label;
    private final TransportSource transportSource;
    private final LongSupplier lastBytesMs;
    private final LongConsumer stampLastBytesMs;
    private final IntSupplier timeoutMs;

    /** The peer generation currently being watched. */
    private Transport watched;

    public LivenessWatch(String label, TransportSource transportSource,
                         LongSupplier lastBytesMs, LongConsumer stampLastBytesMs,
                         IntSupplier timeoutMs) {
        this.label = label;
        this.transportSource = transportSource;
        this.lastBytesMs = lastBytesMs;
        this.stampLastBytesMs = stampLastBytesMs;
        this.timeoutMs = timeoutMs;
    }

    /** Runs one check. Cheap enough to call on a one-second tick. */
    public void check() {
        Transport transport = transportSource.current();
        long now = System.currentTimeMillis();

        if (transport == null || transport.isClosed()) {
            // No peer: keep the baseline fresh so the next one starts with a full budget.
            watched = null;
            stampLastBytesMs.accept(now);
            return;
        }

        if (transport != watched) {
            // A new peer must not be judged against the previous peer's timestamp.
            watched = transport;
            stampLastBytesMs.accept(now);
            System.out.println(label + ": watching new peer " + transport.remoteAddress());
            return;
        }

        long last = lastBytesMs.getAsLong();
        if (last == 0) {
            stampLastBytesMs.accept(now);
            return;
        }

        long timeout = Math.max(1, timeoutMs.getAsInt());
        long silent = now - last;
        if (silent <= timeout) {
            return;
        }

        System.out.println(label + ": peer silent for " + silent + "ms (timeout "
                + timeout + "ms) — closing the transport.");
        transport.close();
        watched = null;
        stampLastBytesMs.accept(0);
    }

    /** Whether a transport is currently being watched (for diagnostics/tests). */
    public boolean isWatchingPeer() {
        return watched != null;
    }
}
