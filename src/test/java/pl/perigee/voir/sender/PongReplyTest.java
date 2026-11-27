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
 * The host is silent while the screen is still — no dirty tiles, deduped
 * cursor — so the viewer's liveness check would kill a healthy connection.
 * The host must therefore answer every NOOP with PONG.
 */
class PongReplyTest {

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
    void noopIsAnsweredWithPong() throws Exception {
        transport = new ServerTransport(0);
        connection = new SenderConnection(transport, new TestSupport.RecordingInputExecutor());
        TestSupport.startThreads(transport, connection);

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("peer accepted", () -> transport.current() != null, 5000);

        List<Message> received = new CopyOnWriteArrayList<>();
        pl.perigee.voir.viewer.Receiver receiver = new pl.perigee.voir.viewer.Receiver();
        receiver.setMessageDispatcher(received::add);
        TestSupport.pump(peer.getInputStream(), receiver::accept);

        Transmitter viewer = new Transmitter(peer.getOutputStream());
        viewer.sendNoop();

        TestSupport.awaitTrue("a pong arrives", () -> !received.isEmpty(), 5000);
        assertInstanceOf(Message.Pong.class, received.get(0));

        // Repeated heartbeats keep being answered.
        viewer.sendNoop();
        TestSupport.awaitTrue("every heartbeat is answered", () -> received.size() >= 2, 5000);
        assertTrue(received.stream().allMatch(m -> m instanceof Message.Pong));
    }
}
