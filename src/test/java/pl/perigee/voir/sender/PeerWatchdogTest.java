package pl.perigee.voir.sender;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.TestSupport;
import pl.perigee.voir.transport.ServerTransport;
import pl.perigee.voir.transport.Transport;
import pl.perigee.voir.viewer.Transmitter;
import java.io.IOException;
import java.net.Socket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The wedge this watchdog exists for: a peer that connects and then goes mute
 * (lid closed, wifi drop, killed process). {@code Transport.isClosed()} never
 * notices, so the sender waits forever and refuses new peers. The watchdog
 * closes the transport and frees the accept loop.
 */
class PeerWatchdogTest {

    private ServerTransport transport;
    private SenderConnection connection;
    private PeerWatchdog watchdog;
    private Socket peer;

    @BeforeEach
    void resetState() {
        SenderMemory memory = SenderMemory.getInstance();
        memory.getSkipHarvesting().set(false);
        memory.getAutoSend().set(false);
        memory.getKillswitch().set(false);
        memory.getTransmitting().set(false);
        memory.getLastPeerBytesMs().set(0);
        memory.getPeerTimeoutMs().set(200);
    }

    @AfterEach
    void tearDown() {
        if (watchdog != null) {
            watchdog.stop();
        }
        if (connection != null) {
            connection.stop();
        }
        if (peer != null) {
            try {
                peer.close();
            } catch (IOException ignored) {
                // Ignore.
            }
        }
        if (transport != null) {
            transport.close();
            transport.stop();
        }
    }

    @Test
    void silentPeerIsDropped() throws Exception {
        startSender();

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("peer accepted", () -> transport.current() != null, 5000);

        // The peer says nothing at all: heartbeat timeout kicks in.
        TestSupport.awaitTrue("watchdog closed the silent peer", () -> {
            Transport current = transport.current();
            return current == null || current.isClosed();
        }, 5000);
    }

    @Test
    void chattyPeerIsSpared() throws Exception {
        startSender();

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("peer accepted", () -> transport.current() != null, 5000);

        // NOOP every 100 ms, well inside the 200 ms timeout.
        Transmitter heartbeat = new Transmitter(peer.getOutputStream());
        long deadline = System.currentTimeMillis() + 1200;
        while (System.currentTimeMillis() < deadline) {
            heartbeat.sendNoop();
            Thread.sleep(100);
        }

        Transport current = transport.current();
        assertNotNull(current, "the chatty peer must still be served");
        assertTrue(!current.isClosed(), "a chatty peer must never be dropped");
        assertTrue(SenderMemory.getInstance().getLastPeerBytesMs().get() > 0,
                "incoming bytes are stamped");
        assertTrue(watchdog.health().errors() == 0, "watchdog ticked without errors");
    }

    /** Starts a server transport, a sender connection and the watchdog on their own threads. */
    private void startSender() throws Exception {
        transport = new ServerTransport(0);
        connection = new SenderConnection(transport, new TestSupport.RecordingInputExecutor());
        watchdog = new PeerWatchdog(transport);
        for (LoopRunner r : new LoopRunner[]{transport, connection, watchdog}) {
            TestSupport.startThreads(r);
        }
        TestSupport.awaitTrue("transport listening", () -> transport.getPort() > 0, 2000);
    }
}
