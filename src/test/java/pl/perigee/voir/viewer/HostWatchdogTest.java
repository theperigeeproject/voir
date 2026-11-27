package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.TestSupport;
import pl.perigee.voir.transport.ServerTransport;
import pl.perigee.voir.transport.Transport;
import java.io.IOException;
import java.net.Socket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Viewer-side liveness. A host that vanishes without a FIN/RST still looks
 * connected, so the viewer sits on a frozen picture forever. The host answers
 * every NOOP with PONG, and silence past the timeout means it is gone.
 */
class HostWatchdogTest {

    private ServerTransport transport;
    private ViewerConnection connection;
    private HostWatchdog watchdog;
    private Socket peer;

    @BeforeEach
    void resetState() {
        ViewerMemory memory = ViewerMemory.getInstance();
        memory.getFrameVersion().set(0);
        memory.getTilesInFrame().set(0);
        memory.getPendingTiles().clear();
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
    void silentHostIsDropped() throws Exception {
        startViewer();

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("host accepted", () -> transport.current() != null, 5000);

        // The host never answers a heartbeat: the watchdog must give up on it.
        TestSupport.awaitTrue("watchdog closed the silent host", () -> {
            Transport current = transport.current();
            return current == null || current.isClosed();
        }, 5000);
    }

    @Test
    void answeringHostIsSpared() throws Exception {
        startViewer();

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("host accepted", () -> transport.current() != null, 5000);

        // PONG every 100 ms, well inside the 200 ms timeout.
        pl.perigee.voir.sender.Transmitter host = new pl.perigee.voir.sender.Transmitter(
                peer.getOutputStream());
        long deadline = System.currentTimeMillis() + 1200;
        while (System.currentTimeMillis() < deadline) {
            host.sendPong();
            Thread.sleep(100);
        }

        Transport current = transport.current();
        assertNotNull(current, "the answering host must still be served");
        assertTrue(!current.isClosed(), "an answering host must never be dropped");
        assertTrue(watchdog.health().errors() == 0, "watchdog ticked without errors");
    }

    /** Starts a server transport, a viewer connection and the watchdog on their own threads. */
    private void startViewer() throws Exception {
        transport = new ServerTransport(0);
        connection = new ViewerConnection(transport);
        watchdog = new HostWatchdog(transport);
        for (LoopRunner r : new LoopRunner[]{transport, connection, watchdog}) {
            TestSupport.startThreads(r);
        }
        TestSupport.awaitTrue("transport listening", () -> transport.getPort() > 0, 2000);
    }
}
