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
 * A sender started with force-read-only streams and answers control commands
 * (NOOP -> PONG) but never executes remote input (move / buttons / scroll /
 * keys).
 */
class SenderForceReadOnlyTest {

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
    void forceReadOnlyIgnoresInputButAnswersControl() throws Exception {
        TestSupport.RecordingInputExecutor input = new TestSupport.RecordingInputExecutor();
        transport = new ServerTransport(0);
        connection = new SenderConnection(transport, input, true);
        TestSupport.startThreads(transport, connection);

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("peer accepted", () -> transport.current() != null, 5000);

        List<Message> received = new CopyOnWriteArrayList<>();
        pl.perigee.voir.viewer.Receiver receiver = new pl.perigee.voir.viewer.Receiver();
        receiver.setMessageDispatcher(received::add);
        TestSupport.pump(peer.getInputStream(), receiver::accept);

        Transmitter viewer = new Transmitter(peer.getOutputStream());
        // Input commands, sent before the control command, are processed first.
        viewer.sendMove(5, 6);
        viewer.sendLeftDown();
        viewer.sendKeyDown(65); // 'A'
        viewer.sendScroll(1);
        // Control command — must still be answered despite force-read-only.
        viewer.sendNoop();

        TestSupport.awaitTrue("control still answered", () -> !received.isEmpty(), 5000);
        assertInstanceOf(Message.Pong.class, received.get(0));

        // The NOOP is dispatched strictly after the input commands, so once the
        // PONG is back, all prior input has been processed (and must be ignored).
        assertTrue(input.calls.isEmpty(), "no remote input may be executed: " + input.calls);
    }
}
