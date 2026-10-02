package dev.remotedesktop.transport;

/**
 * Provides the current established {@link Transport}, or {@code null} when no
 * connection is active.
 *
 * <p>Both {@link ServerTransport} (listens) and {@link ClientTransport}
 * (dials) implement this. A functional role (host or viewer) consumes it
 * without caring which transport role produced the connection.</p>
 */
public interface TransportSource {

    /** The currently established connection, or {@code null}. */
    Transport current();
}
