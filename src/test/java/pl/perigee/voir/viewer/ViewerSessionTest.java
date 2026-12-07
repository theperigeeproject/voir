package pl.perigee.voir.viewer;

import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Command;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.sender.Transmitter;
import pl.perigee.voir.transport.Transport;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * A new connection must start a new session, even if it replaces the old one
 * between two ticks of the viewer loop. The loop is ticked by hand to pin that.
 */
class ViewerSessionTest {

    private final ViewerMemory memory = ViewerMemory.getInstance();
    private volatile Transport current;

    @Test
    @Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD) // tick() may block in a read
    void aReplacedConnectionStartsANewSession() throws Exception {
        memory.getTilesInFrame().set(0);
        memory.getPendingTiles().clear();
        ViewerConnection viewer = new ViewerConnection(() -> current);

        try (ServerSocket server = new ServerSocket(0);
             Socket oldHost = new Socket("localhost", server.getLocalPort());
             Socket oldViewer = server.accept();
             Socket newHost = new Socket("localhost", server.getLocalPort());
             Socket newViewer = server.accept()) {

            // The first connection is replaced in the middle of a frame.
            current = new Transport(oldViewer);
            new Transmitter(oldHost.getOutputStream())
                    .sendSubImage(0, 0, 64, 64, Protocol.TYPE_JPG, new byte[100]);
            viewer.tick();
            assertEquals(1, memory.getTilesInFrame().get());
            current.close();
            current = new Transport(newViewer);

            viewer.sendNoop(); // still goes to the old connection and fails
            assertFalse(current.isClosed(), "the new connection must survive");

            Transmitter host = new Transmitter(newHost.getOutputStream());
            host.sendSubImage(0, 0, 64, 64, Protocol.TYPE_JPG, new byte[10]);
            host.sendFrameEnd();
            int before = memory.getFrameVersion().get();
            TestSupport.awaitTrue("frame on the new connection", () -> {
                viewer.tick();
                return memory.getFrameVersion().get() > before;
            }, 5000);

            List<Command> commands = new CopyOnWriteArrayList<>();
            pl.perigee.voir.sender.Receiver receiver = new pl.perigee.voir.sender.Receiver();
            receiver.setCommandDispatcher(commands::add);
            TestSupport.pump(newHost.getInputStream(), receiver::accept);
            TestSupport.awaitTrue("AUTO and DUMP on the new connection",
                    () -> commands.containsAll(List.of(new Command.Auto(), new Command.Dump())), 2000);
            assertEquals(1, memory.getLastFrameTiles().get(), "tiles of the new frame only");
            assertEquals(10, memory.getLastFrameBytes().get(), "bytes of the new frame only");
            assertEquals(1, memory.getLastUpdatedRegions().get().size(), "regions of the new frame only");
            assertEquals(1, memory.getPendingTiles().size(), "tiles of the new session only");
        } finally {
            memory.getTilesInFrame().set(0);
            memory.getPendingTiles().clear();
        }
    }
}
