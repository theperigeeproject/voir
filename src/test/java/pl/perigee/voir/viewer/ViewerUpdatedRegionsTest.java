package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.sender.FrameData;
import pl.perigee.voir.sender.SenderConnection;
import pl.perigee.voir.sender.SenderMemory;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.ServerTransport;
import java.awt.Rectangle;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The updated-regions overlay depends on the connection recording which tile
 * rectangles arrived in each frame and stamping the frame-boundary time. This
 * pins that plumbing over a real loopback connection; the red flash itself is a
 * pure paint concern and is not exercised here (no headless rendering).
 */
class ViewerUpdatedRegionsTest {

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
        sm.getSkipHarvesting().set(false);
        sm.getTransmitting().set(false);
        sm.getAutoSend().set(false);
        sm.getTransmitter().set(null);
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
        vm.getShowUpdateRegions().set(false);
        vm.getLastUpdatedRegions().set(List.of());
        vm.getLastFrameCompletedMs().set(0);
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
    void recordsUpdatedRegionsAndTimestampOnFrameBoundary() throws Exception {
        senderTransport = new ServerTransport(0);
        int port = senderTransport.getPort();
        SenderConnection sender = new SenderConnection(senderTransport,
                new TestSupport.RecordingInputExecutor());

        viewerTransport = new ClientTransport("localhost", port, 50);
        ConnectableViewerConnection viewer = new ConnectableViewerConnection(viewerTransport);

        start(senderTransport, sender, viewerTransport, viewer);
        viewer.connect("localhost", port);

        TestSupport.awaitTrue("a frame arrives",
                () -> ViewerMemory.getInstance().getFrameVersion().get() > 0, 5000);

        ViewerMemory vm = ViewerMemory.getInstance();
        List<Rectangle> regions = vm.getLastUpdatedRegions().get();
        assertEquals(1, regions.size(), "one changed tile in the seeded frame");
        assertEquals(new Rectangle(0, 0, 64, 64), regions.get(0));
        assertTrue(vm.getLastFrameCompletedMs().get() > 0, "frame-boundary time stamped");
    }

    @Test
    void toggleDefaultsOff() {
        assertFalse(ViewerMemory.getInstance().getShowUpdateRegions().get(),
                "the overlay is opt-in");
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
