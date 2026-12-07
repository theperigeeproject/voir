package pl.perigee.voir.sender;

import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Message;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.transport.ServerTransport;
import pl.perigee.voir.viewer.Transmitter;
import java.awt.image.BufferedImage;
import java.net.Socket;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A frame superseded before it was sent may be dropped, but the tiles it changed
 * must still reach the viewer with the next frame.
 *
 * <p>The compressor and the connection are ticked by hand, so the interleaving
 * is deterministic.</p>
 */
class SupersededFrameTest {

    private static final int TILE = 64;

    private final SenderMemory memory = SenderMemory.getInstance();
    private final int originalTileSize = memory.getTileSize().get();
    private final int originalCodec = memory.getCodecType().get();
    private final int originalThreads = memory.getWorkerThreads().get();

    /** What the viewer currently holds: latest bytes per tile x-offset. */
    private final Map<Integer, byte[]> viewerTiles = new ConcurrentHashMap<>();
    private final AtomicInteger framesReceived = new AtomicInteger();

    private final Compressor compressor = new Compressor(1);
    private ServerTransport transport;
    private SenderConnection connection;
    private Socket peer;

    @BeforeEach
    void connectViewer() throws Exception {
        memory.getTransmitting().set(false);
        memory.getAutoSend().set(false);
        memory.getFrame().set(null);
        memory.getTileSize().set(TILE);
        memory.getCodecType().set(Protocol.TYPE_PNG);

        transport = new ServerTransport(0);
        connection = new SenderConnection(transport, new TestSupport.RecordingInputExecutor());
        TestSupport.startThreads(transport);
        peer = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("peer accepted", () -> transport.current() != null, 5000);

        pl.perigee.voir.viewer.Receiver receiver = new pl.perigee.voir.viewer.Receiver();
        receiver.setMessageDispatcher(m -> {
            if (m instanceof Message.SubImage tile) {
                viewerTiles.put(tile.x(), tile.data());
            } else if (m instanceof Message.FrameEnd) {
                framesReceived.incrementAndGet();
            }
        });
        TestSupport.pump(peer.getInputStream(), receiver::accept);
        new Transmitter(peer.getOutputStream()).sendAuto();
        TestSupport.awaitTrue("streaming enabled", () -> {
            connection.tick();
            return memory.getAutoSend().get();
        }, 5000);
    }

    @AfterEach
    void tearDown() throws Exception {
        peer.close();
        transport.stop();
        transport.close();
        memory.getAutoSend().set(false);
        memory.getTransmitter().set(null);
        memory.getFrame().set(null);
        memory.getTileSize().set(originalTileSize);
        memory.getCodecType().set(originalCodec);
        memory.getWorkerThreads().set(originalThreads);
        memory.getClientConnected().set(false);
    }

    @Test
    void tilesChangedInASupersededFrameStillReachTheViewer() throws Exception {
        compress(0x000000, 0x000000);
        send();

        compress(0xFF0000, 0x000000); // left tile changes; never sent...
        compress(0xFF0000, 0x00FF00); // ...because the right tile changes first
        send();

        FrameData latest = memory.getFrame().get();
        assertArrayEquals(latest.buffers[1], viewerTiles.get(TILE), "right tile (latest frame)");
        assertArrayEquals(latest.buffers[0], viewerTiles.get(0), "left tile (superseded frame)");
    }

    @Test
    void tilesTheViewerAlreadyHasAreNotResent() throws Exception {
        compress(0x000000, 0x000000);
        send();
        viewerTiles.clear();

        compress(0xFF0000, 0x000000);
        send();

        assertEquals(Set.of(0), viewerTiles.keySet());
    }

    /** Captures and compresses a two-tile screen with the given tile colours. */
    private void compress(int left, int right) {
        BufferedImage screen = new BufferedImage(2 * TILE, TILE, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < 2 * TILE; x++) {
                screen.setRGB(x, y, x < TILE ? left : right);
            }
        }
        memory.setBack(screen);
        memory.swap();
        memory.getHarvestTimestamp().incrementAndGet();
        compressor.tick();
    }

    /** Runs one send tick and waits until the viewer has the whole frame. */
    private void send() throws Exception {
        int before = framesReceived.get();
        connection.tick();
        TestSupport.awaitTrue("frame received", () -> framesReceived.get() > before, 5000);
    }
}
