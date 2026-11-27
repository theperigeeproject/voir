package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.sender.FrameData;
import pl.perigee.voir.sender.SenderConnection;
import pl.perigee.voir.sender.SenderMemory;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.ServerTransport;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Connecting is enough: the viewer asks for a frame and starts streaming on its
 * own, so a fresh viewer is never a blank window waiting for a menu click.
 *
 * <p>DUMP and AUTO must both be honoured, and the full frame must be sent only
 * once — the AUTO path must not resend the same changed tiles straight after.</p>
 */
class ViewerAutoConnectTest {

    private final List<LoopRunner> runners = new CopyOnWriteArrayList<>();
    private ServerTransport senderTransport;
    private ClientTransport viewerTransport;

    @BeforeEach
    void resetState() {
        SenderMemory sm = SenderMemory.getInstance();
        sm.getScreenX().set(1920);
        sm.getScreenY().set(1080);
        sm.getOutputWidth().set(1280);
        sm.getOutputHeight().set(720);
        sm.getTileSize().set(64);
        sm.getCodecType().set(Protocol.TYPE_JPG);
        sm.getMouseX().set(100);
        sm.getMouseY().set(200);
        sm.getSkipHarvesting().set(false);
        sm.getTransmitting().set(false);
        sm.getAutoSend().set(false);
        sm.getTransmitter().set(null);
        sm.getLastPeerBytesMs().set(0);
        sm.getFrame().set(singleTileFrame());
        sm.getGeneration().set(1);

        ViewerMemory vm = ViewerMemory.getInstance();
        vm.getFrameVersion().set(0);
        vm.getTilesInFrame().set(0);
        vm.getLastFrameTiles().set(0);
        vm.getLastFrameTotalTiles().set(0);
        vm.getPendingTiles().clear();
        vm.getNativeWidth().set(0);
        vm.getNativeHeight().set(0);
        vm.getDisplayWidth().set(0);
        vm.getDisplayHeight().set(0);
        vm.getTileSize().set(0);
    }

    @AfterEach
    void tearDown() {
        for (LoopRunner r : runners) {
            r.stop();
        }
        if (senderTransport != null) {
            senderTransport.close();
        }
        if (viewerTransport != null) {
            viewerTransport.close();
        }
        runners.clear();
    }

    @Test
    void connectingStartsStreamingWithoutAnyMenuClick() throws Exception {
        senderTransport = new ServerTransport(0);
        int port = senderTransport.getPort();
        SenderConnection sender = new SenderConnection(senderTransport,
                new TestSupport.RecordingInputExecutor());

        viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        viewer.connect("localhost", port);

        TestSupport.awaitTrue("sender sees a peer", () -> senderTransport.current() != null, 5000);

        // Nothing is sent from the test: the viewer must ask for both itself.
        TestSupport.awaitTrue("streaming switched on automatically",
                () -> SenderMemory.getInstance().getAutoSend().get(), 5000);
        TestSupport.awaitTrue("a frame arrives without being asked",
                () -> ViewerMemory.getInstance().getFrameVersion().get() > 0, 5000);

        assertEquals(1920, ViewerMemory.getInstance().getNativeWidth().get());
        assertEquals(1080, ViewerMemory.getInstance().getNativeHeight().get());
        assertEquals(64, ViewerMemory.getInstance().getTileSize().get());
        assertEquals(1, ViewerMemory.getInstance().getLastFrameTiles().get());

        // The full frame was streamed once; generation never advanced, so the
        // AUTO path must not resend the same tiles.
        Thread.sleep(400);
        assertEquals(1, ViewerMemory.getInstance().getFrameVersion().get(),
                "the changed tiles must not be sent a second time right after the full frame");
    }

    /** Starts each runner on its own daemon thread, tracking it for teardown. */
    private void start(LoopRunner... loopRunners) {
        for (LoopRunner r : loopRunners) {
            runners.add(r);
        }
        TestSupport.startThreads(loopRunners);
    }

    private static FrameData singleTileFrame() {
        byte[] jpeg = new byte[32];
        for (int i = 0; i < jpeg.length; i++) {
            jpeg[i] = (byte) i;
        }
        return new FrameData(new byte[][]{jpeg}, new int[]{Protocol.TYPE_JPG},
                new boolean[]{true}, 1, 1, 64, 64, 64);
    }
}
