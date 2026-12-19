package pl.perigee.voir.sender;

import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Message;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.transport.Transport;
import pl.perigee.voir.viewer.Transmitter;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sender's session belongs to one connection and ends with it. The loop is
 * ticked by hand, so a connection can be replaced between two ticks.
 */
class SenderSessionTest {

    private final SenderMemory memory = SenderMemory.getInstance();
    private volatile Transport current;
    private final SenderConnection connection =
            new SenderConnection(() -> current, new TestSupport.RecordingInputExecutor());
    private ServerSocket server;

    /** The sender's end of the latest connection. */
    private Socket senderSide;

    @BeforeEach
    void setUp() throws IOException {
        memory.getTransmitting().set(false);
        memory.getAutoSend().set(false);
        memory.getTransmitter().set(null);
        publish(1);
        server = new ServerSocket(0);
    }

    @AfterEach
    void tearDown() throws IOException {
        server.close();
        memory.getAutoSend().set(false);
        memory.getTransmitter().set(null);
        memory.getClientConnected().set(false);
        memory.getFrame().set(null);
    }

    @Test
    void aReplacedConnectionIsNotClosedWithTheOldSession() throws Exception {
        try (Socket oldViewer = connect()) {
            startStreaming(oldViewer);
            current.close();
        }
        publish(2); // something to send on the next tick

        try (Socket newViewer = connect()) {
            connection.tick();
            assertFalse(current.isClosed(), "the new connection must survive");

            List<Message> received = new CopyOnWriteArrayList<>();
            pl.perigee.voir.viewer.Receiver receiver = new pl.perigee.voir.viewer.Receiver();
            receiver.setMessageDispatcher(received::add);
            TestSupport.pump(newViewer.getInputStream(), receiver::accept);
            startStreaming(newViewer);
            TestSupport.awaitTrue("a frame on the new connection",
                    () -> received.stream().anyMatch(Message.FrameEnd.class::isInstance), 5000);
        }
    }

    @Test
    void aSendFailureEndsTheSessionCleanly() throws Exception {
        try (Socket viewer = connect()) {
            startStreaming(viewer);
            // Both a changed resolution and a new frame are due, and every write fails.
            memory.getScreenX().incrementAndGet();
            publish(2);
            senderSide.shutdownOutput();

            assertDoesNotThrow(connection::tick);
            assertTrue(current.isClosed());
        }
    }

    private Socket connect() throws IOException {
        Socket viewer = new Socket("localhost", server.getLocalPort());
        senderSide = server.accept();
        current = new Transport(senderSide);
        return viewer;
    }

    private void startStreaming(Socket viewer) throws Exception {
        new Transmitter(viewer.getOutputStream()).sendAuto();
        TestSupport.awaitTrue("streaming", () -> {
            connection.tick();
            return memory.getAutoSend().get();
        }, 5000);
    }

    private void publish(long generation) {
        memory.getFrame().set(new FrameData(new byte[][]{new byte[32]}, new int[]{Protocol.TYPE_JPG},
                generation, new long[]{generation}, 1, 1, 64, 64, 64));
        memory.getGeneration().set(generation);
    }
}
