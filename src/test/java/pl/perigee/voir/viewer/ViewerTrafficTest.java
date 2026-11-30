package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.TestSupport;
import pl.perigee.voir.protocol.Command;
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

/**
 * Pins the traffic counter (bytes per frame, summed over tile data and
 * snapshotted on {@code FRM}) and the settings mirror (the viewer records the
 * codec / thread count / quality / intervals it requests, since the sender
 * does not broadcast them).
 */
class ViewerTrafficTest {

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
        vm.getLastFrameBytes().set(0);
        vm.getPendingTiles().clear();
        vm.getNativeWidth().set(0);
        vm.getNativeHeight().set(0);
        vm.getDisplayWidth().set(0);
        vm.getDisplayHeight().set(0);
        vm.getTileSize().set(0);
        vm.getCodec().set(Command.Codec.JPG);
        vm.getWorkerThreads().set(Runtime.getRuntime().availableProcessors());
        vm.getCompressionQuality().set(70);
        vm.getHarvestIntervalMs().set(250);
        vm.getCompressionIntervalMs().set(150);
        vm.getCursorIntervalMs().set(50);
        vm.getSendIntervalMs().set(50);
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
    void sumsTileDataBytesOnFrameBoundary() throws Exception {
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

        // The seeded frame is a single 32-byte JPEG tile.
        assertEquals(32, ViewerMemory.getInstance().getLastFrameBytes().get());
    }

    @Test
    void mirrorsSettingsTheViewerRequests() {
        ViewerConnection viewer = new ViewerConnection(new ServerTransport(0));
        ViewerMemory vm = ViewerMemory.getInstance();

        viewer.sendSetCodec(Command.Codec.PNG);
        viewer.sendSetThreads(3);
        viewer.sendSetQuality(42);
        viewer.sendSetHarvestInterval(333);
        viewer.sendSetCompressInterval(222);
        viewer.sendSetCursorInterval(11);
        viewer.sendSetSendInterval(33);

        assertEquals(Command.Codec.PNG, vm.getCodec().get());
        assertEquals(3, vm.getWorkerThreads().get());
        assertEquals(42, vm.getCompressionQuality().get());
        assertEquals(333, vm.getHarvestIntervalMs().get());
        assertEquals(222, vm.getCompressionIntervalMs().get());
        assertEquals(11, vm.getCursorIntervalMs().get());
        assertEquals(33, vm.getSendIntervalMs().get());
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
