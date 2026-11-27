package pl.perigee.voir.sender;

import pl.perigee.voir.TestSupport;
import pl.perigee.voir.transport.ServerTransport;
import pl.perigee.voir.viewer.Transmitter;
import java.io.IOException;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A bad key code (macOS sends VK_UNDEFINED) must not abort the rest of the
 * tick — otherwise a held key skips the frame send every single tick.
 */
class BadKeyCodeTest {

    private ServerTransport transport;
    private SenderConnection connection;
    private Socket peer;

    /** Records calls; throws on keyPress, like Robot does for an invalid code. */
    private static final class ExplodingKeyInput implements InputExecutor {
        private final List<String> calls = new CopyOnWriteArrayList<>();

        @Override
        public void mouseMove(int x, int y) {
            calls.add("move " + x + ":" + y);
        }

        @Override
        public void mousePress(int mask) {
            calls.add("press " + mask);
        }

        @Override
        public void mouseRelease(int mask) {
            calls.add("release " + mask);
        }

        @Override
        public void mouseWheel(int amount) {
            calls.add("wheel " + amount);
        }

        @Override
        public void keyPress(int vk) {
            calls.add("keyPress " + vk);
            throw new IllegalArgumentException("Invalid key code");
        }

        @Override
        public void keyRelease(int vk) {
            calls.add("keyRelease " + vk);
        }
    }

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
    void illegalKeyCodeDoesNotAbortTheTick() throws Exception {
        ExplodingKeyInput input = new ExplodingKeyInput();
        transport = new ServerTransport(0);
        connection = new SenderConnection(transport, input);
        TestSupport.startThreads(transport, connection);

        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("peer accepted", () -> transport.current() != null, 5000);

        Transmitter wire = new Transmitter(peer.getOutputStream());
        wire.sendKeyDown(0);   // invalid code -> Robot throws
        wire.sendMove(5, 6);   // must still be executed, in the same or the next tick

        TestSupport.awaitTrue("command after the bad key is still processed",
                () -> input.calls.contains("move 5:6"), 5000);

        assertEquals("keyPress 0", input.calls.get(0));
        assertTrue(connection.health().errors() == 0,
                "the exception must not escape the tick: " + connection.health().lastError());
        assertTrue(connection.health().alive(), "the connection loop is still running");
    }
}
