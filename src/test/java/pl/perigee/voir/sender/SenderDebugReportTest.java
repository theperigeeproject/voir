package pl.perigee.voir.sender;

import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Message;
import pl.perigee.voir.transport.ServerTransport;
import pl.perigee.voir.viewer.Transmitter;
import java.io.IOException;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A live sender answers {@code DEBUG} with its own state — the whole point is
 * asking a stuck sender what it is doing, without a restart and without a
 * debugger.
 */
class SenderDebugReportTest {

    private ServerTransport transport;
    private SenderConnection connection;
    private Socket peer;

    @BeforeEach
    void resetState() {
        SenderMemory memory = SenderMemory.getInstance();
        memory.getSkipHarvesting().set(false);
        memory.getAutoSend().set(false);
        memory.getTransmitting().set(false);
        memory.getLastPeerBytesMs().set(0);
    }

    @AfterEach
    void tearDown() {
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
            transport.stop();
            transport.close();
        }
    }

    @Test
    void debugCommandReturnsTheSenderState() throws Exception {
        transport = new ServerTransport(0);
        connection = new SenderConnection(transport, new TestSupport.RecordingInputExecutor());
        TestSupport.startThreads(transport, connection);

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("peer accepted", () -> transport.current() != null, 5000);

        List<Message> received = new CopyOnWriteArrayList<>();
        pl.perigee.voir.viewer.Receiver receiver = new pl.perigee.voir.viewer.Receiver();
        receiver.setMessageDispatcher(received::add);
        TestSupport.pump(peer.getInputStream(), receiver::accept);

        new Transmitter(peer.getOutputStream()).sendDebug();

        TestSupport.awaitTrue("diagnostics report arrives", () -> !received.isEmpty(), 5000);

        Message.Debug report = assertInstanceOf(Message.Debug.class, received.get(0));
        assertTrue(report.text().startsWith("VOIR SENDER DEBUG"), report.text());
        assertTrue(report.text().contains("tile="), report.text());
        assertTrue(report.text().contains("peerTimeout="), report.text());
        assertTrue(report.text().contains("-- loops"), report.text());
        assertTrue(report.text().contains("sender-connection alive=true"), report.text());
    }
}
