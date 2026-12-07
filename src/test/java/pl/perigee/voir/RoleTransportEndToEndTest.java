package pl.perigee.voir;

import pl.perigee.voir.protocol.Message;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.protocol.SuperKeyType;
import pl.perigee.voir.sender.FrameData;
import pl.perigee.voir.sender.SenderConnection;
import pl.perigee.voir.sender.SenderMemory;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.ServerTransport;
import pl.perigee.voir.viewer.ConnectableViewerConnection;
import pl.perigee.voir.viewer.ViewerConnection;
import pl.perigee.voir.viewer.ViewerMemory;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * End-to-end tests wiring the real functional roles (sender / viewer) to the
 * real transport roles (server / client) over real TCP loopback, covering all
 * four role/transport combinations.
 *
 * <p>The sender's {@code Robot} is replaced by a recording fake so these tests
 * run headless and deterministically. Screen data is seeded into
 * {@link SenderMemory} (no real capture).</p>
 */
class RoleTransportEndToEndTest {

    /** Every loop runner started this test, stopped in {@link #tearDown()}. */
    private final List<LoopRunner> runners = new ArrayList<>();
    private final List<Thread> threads = new ArrayList<>();

    /** Every transport started this test, closed in {@link #tearDown()}. */
    private final List<Object> transports = new ArrayList<>();

    @BeforeEach
    void resetState() {
        SenderMemory sm = SenderMemory.getInstance();
        sm.getScreenX().set(0);
        sm.getScreenY().set(0);
        sm.getOutputWidth().set(0);
        sm.getOutputHeight().set(0);
        sm.getTileSize().set(256);
        sm.getCodecType().set(Protocol.TYPE_JPG);
        sm.getFrame().set(null);
        sm.getGeneration().set(0);
        sm.getTransmitting().set(false);
        sm.getSkipHarvesting().set(false);
        sm.getClientConnected().set(false);
        sm.getKillswitch().set(false);
        sm.getMouseX().set(0);
        sm.getMouseY().set(0);
        sm.getHarvestTimestamp().set(0);
        sm.getCompressionQuality().set(70);
        sm.getCompressionScaleDown().set(100);
        sm.getWorkerThreads().set(Runtime.getRuntime().availableProcessors());
        sm.getHarvestIntervalMs().set(250);
        sm.getCompressionIntervalMs().set(150);
        sm.getCursorIntervalMs().set(50);
        sm.getSendIntervalMs().set(50);
        sm.getSuperKeyType().set(SuperKeyType.AUTO);
        sm.getAutoSend().set(false);
        sm.getTransmitter().set(null);

        ViewerMemory vm = ViewerMemory.getInstance();
        vm.getDisplayWidth().set(0);
        vm.getDisplayHeight().set(0);
        vm.getNativeWidth().set(0);
        vm.getNativeHeight().set(0);
        vm.getFrameVersion().set(0);
        vm.getTilesInFrame().set(0);
        vm.getLastFrameTiles().set(0);
        vm.getLastFrameTotalTiles().set(0);
        vm.getIncrementalPaint().set(false);
        vm.getComposedImage().set(null);
        vm.getPendingTiles().clear();
        vm.getTileSize().set(0);
        vm.getCursorX().set(0);
        vm.getCursorY().set(0);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        for (LoopRunner r : runners) {
            r.stop();
        }
        for (Object t : transports) {
            if (t instanceof ServerTransport s) {
                s.close();
            } else if (t instanceof ClientTransport c) {
                c.close();
            }
        }
        TestSupport.joinThreads(threads);
        runners.clear();
        transports.clear();
    }

    @Test
    void senderServer_viewerClient_normalConnection() throws Exception {
        seedSenderFrame();

        ServerTransport senderTransport = new ServerTransport(0);
        int port = senderTransport.getPort();
        TestSupport.RecordingInputExecutor input = new TestSupport.RecordingInputExecutor();
        SenderConnection sender = new SenderConnection(senderTransport, input);

        ClientTransport viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        viewer.connect("localhost", port);

        TestSupport.awaitTrue("sender connected", () -> senderTransport.current() != null, 5000);
        TestSupport.awaitTrue("viewer connected", () -> viewerTransport.current() != null, 5000);

        ViewerMemory vm = ViewerMemory.getInstance();
        sendDumpUntilFrame(viewer, vm);

        assertEquals(1920, vm.getNativeWidth().get());
        assertEquals(1080, vm.getNativeHeight().get());
        assertEquals(1280, vm.getDisplayWidth().get());
        assertEquals(720, vm.getDisplayHeight().get());
        assertEquals(64, vm.getTileSize().get());
        // The cursor (CUR) is sent AFTER the frame boundary (FRM) in a DUMP, so it
        // lands asynchronously relative to the frame-version bump the helper waits
        // on. Await it explicitly rather than asserting it mid-flight.
        TestSupport.awaitTrue("cursor received", () -> vm.getCursorX().get() == 100, 5000);
        assertEquals(100, vm.getCursorX().get());
        assertEquals(200, vm.getCursorY().get());
        assertTrue(vm.getPendingTiles().size() >= 1);
        assertEquals(1, vm.getLastFrameTiles().get(), "one tile in the seeded frame");
        assertEquals(240, vm.getLastFrameTotalTiles().get(), "20x12 grid at 64px tiles");
        // Replies to repeated DUMPs may still be arriving: wait for a frame boundary.
        TestSupport.awaitTrue("tilesInFrame reset on FRM", () -> vm.getTilesInFrame().get() == 0, 5000);
        Message.SubImage tile = vm.getPendingTiles().peek();
        assertEquals(0, tile.x());
        assertEquals(0, tile.y());
        assertEquals(64, tile.w());
        assertEquals(64, tile.h());
        assertEquals(Protocol.TYPE_JPG, tile.type());
    }

    @Test
    void senderClient_viewerServer_reverseConnection() throws Exception {
        seedSenderFrame();

        ServerTransport viewerTransport = new ServerTransport(0);
        int port = viewerTransport.getPort();
        ViewerConnection viewer = new ViewerConnection(viewerTransport);

        ClientTransport senderTransport = new ClientTransport("localhost", port, 50);
        TestSupport.RecordingInputExecutor input = new TestSupport.RecordingInputExecutor();
        SenderConnection sender = new SenderConnection(senderTransport, input);

        start(viewerTransport, viewer, senderTransport, sender);
        senderTransport.connect(); // reverse: sender dials out

        TestSupport.awaitTrue("sender connected", () -> senderTransport.current() != null, 5000);
        TestSupport.awaitTrue("viewer connected", () -> viewerTransport.current() != null, 5000);

        ViewerMemory vm = ViewerMemory.getInstance();
        sendDumpUntilFrame(viewer, vm);

        assertEquals(1920, vm.getNativeWidth().get());
        assertEquals(1080, vm.getNativeHeight().get());
        assertEquals(1280, vm.getDisplayWidth().get());
        assertEquals(720, vm.getDisplayHeight().get());
        assertTrue(vm.getPendingTiles().size() >= 1);
    }

    @Test
    void senderServer_viewerServer_noConnection() throws Exception {
        ServerTransport senderTransport = new ServerTransport(0);
        SenderConnection sender = new SenderConnection(senderTransport, new TestSupport.RecordingInputExecutor());
        ServerTransport viewerTransport = new ServerTransport(0);
        ViewerConnection viewer = new ViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);

        Thread.sleep(300);

        assertNull(senderTransport.current());
        assertNull(viewerTransport.current());
    }

    @Test
    void senderClient_viewerClient_noConnection() throws Exception {
        int port = TestSupport.freePort(); // nothing listens here

        ClientTransport senderTransport = new ClientTransport("localhost", port, 50);
        SenderConnection sender = new SenderConnection(senderTransport, new TestSupport.RecordingInputExecutor());
        ClientTransport viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        senderTransport.connect();
        viewer.connect("localhost", port);

        Thread.sleep(300);

        assertNull(senderTransport.current());
        assertNull(viewerTransport.current());
    }

    @Test
    void senderRejectsUnsupportedTileSizeAndAppliesThreadCount() throws Exception {
        seedSenderFrame();

        ServerTransport senderTransport = new ServerTransport(0);
        int port = senderTransport.getPort();
        TestSupport.RecordingInputExecutor input = new TestSupport.RecordingInputExecutor();
        SenderConnection sender = new SenderConnection(senderTransport, input);

        ClientTransport viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        viewer.connect("localhost", port);
        TestSupport.awaitTrue("connected", () -> viewerTransport.current() != null, 5000);

        ViewerMemory vm = ViewerMemory.getInstance();
        sendDumpUntilFrame(viewer, vm);

        SenderMemory sm = SenderMemory.getInstance();
        int before = sm.getTileSize().get();
        assertEquals(64, before);

        // Unsupported tile size must be ignored.
        viewer.sendSetTileSize(100);
        // Supported tile size must be applied.
        viewer.sendSetTileSize(128);
        // Worker-thread change must be applied (clamped into range).
        viewer.sendSetThreads(3);

        TestSupport.awaitTrue("tile size applied", () -> sm.getTileSize().get() == 128, 5000);
        TestSupport.awaitTrue("threads applied", () -> sm.getWorkerThreads().get() == 3, 5000);
    }

    @Test
    void senderAppliesQualityAndIntervalCommands() throws Exception {
        seedSenderFrame();

        ServerTransport senderTransport = new ServerTransport(0);
        int port = senderTransport.getPort();
        TestSupport.RecordingInputExecutor input = new TestSupport.RecordingInputExecutor();
        SenderConnection sender = new SenderConnection(senderTransport, input);

        ClientTransport viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        viewer.connect("localhost", port);
        TestSupport.awaitTrue("connected", () -> viewerTransport.current() != null, 5000);

        ViewerMemory vm = ViewerMemory.getInstance();
        sendDumpUntilFrame(viewer, vm);

        SenderMemory sm = SenderMemory.getInstance();

        viewer.sendSetQuality(42);
        viewer.sendSetHarvestInterval(333);
        viewer.sendSetCompressInterval(222);
        viewer.sendSetCursorInterval(11);
        viewer.sendSetSendInterval(77);

        TestSupport.awaitTrue("quality applied", () -> sm.getCompressionQuality().get() == 42, 5000);
        TestSupport.awaitTrue("harvest applied", () -> sm.getHarvestIntervalMs().get() == 333, 5000);
        TestSupport.awaitTrue("compression applied", () -> sm.getCompressionIntervalMs().get() == 222, 5000);
        TestSupport.awaitTrue("cursor applied", () -> sm.getCursorIntervalMs().get() == 11, 5000);
        TestSupport.awaitTrue("send applied", () -> sm.getSendIntervalMs().get() == 77, 5000);

        // Out-of-range values are clamped.
        viewer.sendSetQuality(999);
        viewer.sendSetHarvestInterval(0);
        viewer.sendSetCompressInterval(999999);
        viewer.sendSetCursorInterval(-5);
        viewer.sendSetSendInterval(-5);

        TestSupport.awaitTrue("quality clamped", () -> sm.getCompressionQuality().get() == 100, 5000);
        TestSupport.awaitTrue("harvest clamped", () -> sm.getHarvestIntervalMs().get() == 1, 5000);
        TestSupport.awaitTrue("compression clamped", () -> sm.getCompressionIntervalMs().get() == 10000, 5000);
        TestSupport.awaitTrue("cursor clamped", () -> sm.getCursorIntervalMs().get() == 1, 5000);
        TestSupport.awaitTrue("send clamped", () -> sm.getSendIntervalMs().get() == 1, 5000);
    }

    @Test
    void viewerInputCommandsExecuteOnSender() throws Exception {
        seedSenderFrame();

        ServerTransport senderTransport = new ServerTransport(0);
        int port = senderTransport.getPort();
        TestSupport.RecordingInputExecutor input = new TestSupport.RecordingInputExecutor();
        SenderConnection sender = new SenderConnection(senderTransport, input);

        ClientTransport viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        viewer.connect("localhost", port);
        TestSupport.awaitTrue("connected", () -> viewerTransport.current() != null, 5000);

        ViewerMemory vm = ViewerMemory.getInstance();
        sendDumpUntilFrame(viewer, vm); // establishes native/display resolution for scaling

        viewer.sendMove(640, 360);
        viewer.sendLeftDown();
        viewer.sendLeftUp();
        viewer.sendRightDown();
        viewer.sendRightUp();
        viewer.sendScroll(-3);
        viewer.sendKeyDown(65);
        viewer.sendKeyUp(65);
        viewer.sendKeyPress(66);

        TestSupport.awaitTrue("all commands executed", () -> input.calls.size() >= 10, 5000);

        assertEquals("move 960:540", input.calls.get(0));
        assertEquals("press 1024", input.calls.get(1));
        assertEquals("release 1024", input.calls.get(2));
        assertEquals("press 4096", input.calls.get(3));
        assertEquals("release 4096", input.calls.get(4));
        assertEquals("wheel -3", input.calls.get(5));
        assertEquals("keyPress 65", input.calls.get(6));
        assertEquals("keyRelease 65", input.calls.get(7));
        assertEquals("keyPress 66", input.calls.get(8));
        assertEquals("keyRelease 66", input.calls.get(9));
    }

    @Test
    void senderTranslatesSuperKeyAndAppliesCommand() throws Exception {
        seedSenderFrame();
        SenderMemory sm = SenderMemory.getInstance();
        sm.getSuperKeyType().set(SuperKeyType.WIN);

        ServerTransport senderTransport = new ServerTransport(0);
        int port = senderTransport.getPort();
        TestSupport.RecordingInputExecutor input = new TestSupport.RecordingInputExecutor();
        SenderConnection sender = new SenderConnection(senderTransport, input);

        ClientTransport viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        viewer.connect("localhost", port);
        TestSupport.awaitTrue("connected", () -> viewerTransport.current() != null, 5000);

        ViewerMemory vm = ViewerMemory.getInstance();
        sendDumpUntilFrame(viewer, vm);

        // WIN config: both VK_META (157) and VK_WINDOWS (524) remap to VK_WINDOWS.
        viewer.sendKeyDown(KeyEvent.VK_META);
        viewer.sendKeyUp(KeyEvent.VK_META);
        viewer.sendKeyDown(KeyEvent.VK_WINDOWS);
        viewer.sendKeyUp(KeyEvent.VK_WINDOWS);
        TestSupport.awaitTrue("win keys executed", () -> input.calls.size() >= 4, 5000);
        assertEquals("keyPress 524", input.calls.get(0));
        assertEquals("keyRelease 524", input.calls.get(1));
        assertEquals("keyPress 524", input.calls.get(2));
        assertEquals("keyRelease 524", input.calls.get(3));

        // Switch to MAC via the wire command; both now remap to VK_META (157).
        viewer.sendSetSuperKey(SuperKeyType.MAC);
        TestSupport.awaitTrue("superkey mac applied",
                () -> sm.getSuperKeyType().get() == SuperKeyType.MAC, 5000);
        viewer.sendKeyDown(KeyEvent.VK_WINDOWS);
        viewer.sendKeyUp(KeyEvent.VK_WINDOWS);
        TestSupport.awaitTrue("mac keys executed", () -> input.calls.size() >= 6, 5000);
        assertEquals("keyPress 157", input.calls.get(4));
        assertEquals("keyRelease 157", input.calls.get(5));

        // Non-super keys pass through unchanged.
        viewer.sendKeyDown(65);
        TestSupport.awaitTrue("plain key executed", () -> input.calls.size() >= 7, 5000);
        assertEquals("keyPress 65", input.calls.get(6));
    }

    /** Registers runners/transports for cleanup and starts the runner threads. */
    private void start(LoopRunner... loopRunners) {
        for (LoopRunner r : loopRunners) {
            runners.add(r);
            if (r instanceof ServerTransport || r instanceof ClientTransport) {
                transports.add(r);
            }
        }
        threads.addAll(TestSupport.startThreads(loopRunners));
    }

    private static void seedSenderFrame() {
        SenderMemory sm = SenderMemory.getInstance();
        sm.getScreenX().set(1920);
        sm.getScreenY().set(1080);
        sm.getOutputWidth().set(1280);
        sm.getOutputHeight().set(720);
        sm.getTileSize().set(64);
        sm.getCodecType().set(Protocol.TYPE_JPG);
        sm.getMouseX().set(100);
        sm.getMouseY().set(200);

        byte[] jpeg = new byte[32];
        for (int i = 0; i < jpeg.length; i++) {
            jpeg[i] = (byte) i;
        }
        FrameData frame = new FrameData(
                new byte[][]{jpeg},
                new int[]{Protocol.TYPE_JPG},
                new boolean[]{true},
                1, 1, 64, 64, 64);
        sm.getFrame().set(frame);
        sm.getGeneration().set(1);
    }

    private static void sendDumpUntilFrame(ViewerConnection viewer, ViewerMemory vm)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            viewer.sendDump();
            if (vm.getFrameVersion().get() > 0) {
                return;
            }
            Thread.sleep(50);
        }
        fail("viewer never received a frame");
    }
}
