package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.sender.Transmitter;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.ServerTransport;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The viewer's read path must keep up with the host (NFR-0004) and notice at
 * once when the host hangs up.
 */
class ViewerReceiveTest {

    private final ViewerMemory memory = ViewerMemory.getInstance();
    private ServerTransport transport;
    private ViewerConnection viewer;
    private Socket host;
    private final List<Thread> threads = new ArrayList<>();

    @BeforeEach
    void connectHost() throws Exception {
        memory.getPendingTiles().clear();
        memory.getFrameVersion().set(0);
        memory.getTilesInFrame().set(0);
        memory.getLastFrameTiles().set(0);
        transport = new ServerTransport(0);
        viewer = new ViewerConnection(transport);
        start(transport, viewer);
        host = new Socket("localhost", transport.getPort());
        TestSupport.awaitTrue("host accepted", () -> transport.current() != null, 5000);
    }

    @AfterEach
    void tearDown() throws Exception {
        viewer.stop();
        transport.stop();
        transport.close();
        host.close();
        for (Thread t : threads) {
            t.join(5000);
        }
        memory.getPendingTiles().clear();
    }

    /** Starts each loop on its own thread, which {@link #tearDown()} waits for. */
    private void start(LoopRunner... loops) {
        for (LoopRunner loop : loops) {
            Thread t = new Thread(loop::run, "test-" + loop.getName());
            t.setDaemon(true);
            t.start();
            threads.add(t);
        }
    }

    @Test
    void receivesABurstWithoutThrottlingTheHost() throws Exception {
        // 16 MiB. Reading once per 50 ms tick managed ~2 MiB/s, i.e. ~8 s.
        int tiles = 256;
        byte[] data = new byte[64 * 1024];
        Transmitter sender = new Transmitter(host.getOutputStream());

        Thread burst = new Thread(() -> {
            try {
                for (int i = 0; i < tiles; i++) {
                    sender.sendSubImage(0, 0, 64, 64, Protocol.TYPE_JPG, data);
                }
                sender.sendFrameEnd();
            } catch (IOException ignored) {
                // Torn down after a failed wait.
            }
        }, "test-burst");
        burst.setDaemon(true);
        burst.start();

        TestSupport.awaitTrue("16 MiB burst", () -> memory.getFrameVersion().get() == 1, 3000);
        assertEquals(tiles, memory.getLastFrameTiles().get());
    }

    @Test
    void dropsTheSessionAsSoonAsTheHostHangsUp() throws Exception {
        var session = transport.current();
        // A clean end of stream. Closing with unread input would send a reset instead.
        host.shutdownOutput();
        TestSupport.awaitTrue("session closed", session::isClosed, 2000);
    }

    @Test
    void waitsBeforeRedialingAHostThatHangsUpAtOnce() throws Exception {
        // E.g. a tunnel or a proxy whose target is down: it accepts, then closes.
        try (ServerSocket proxy = new ServerSocket(0)) {
            AtomicInteger dials = new AtomicInteger();
            Thread hangUp = new Thread(() -> {
                try {
                    while (true) {
                        Socket s = proxy.accept();
                        dials.incrementAndGet();
                        s.shutdownOutput();
                    }
                } catch (IOException ignored) {
                    // Closed at the end of the test.
                }
            }, "test-proxy");
            hangUp.setDaemon(true);
            hangUp.start();

            ClientTransport client = new ClientTransport("localhost", proxy.getLocalPort(), 400);
            ViewerConnection dialing = new ViewerConnection(client);
            start(client, dialing);
            client.connect();
            Thread.sleep(1500);
            int count = dials.get();
            client.stop();
            dialing.stop();
            client.close();

            assertTrue(count >= 2 && count <= 4, "one dial per 400 ms expected, got " + count + " in 1.5 s");
        }
    }
}
