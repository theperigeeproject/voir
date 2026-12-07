package pl.perigee.voir.viewer;

import pl.perigee.voir.LoopRunner;
import pl.perigee.voir.protocol.Message;
import pl.perigee.voir.protocol.SuperKeyType;
import pl.perigee.voir.transport.Transport;
import pl.perigee.voir.transport.TransportSource;
import java.awt.Rectangle;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Viewer-side functional role: watches and controls a host.
 *
 * <p>Consumes a {@link TransportSource} (server or client — it does not care),
 * reads incoming host messages, and sends commands. The viewer starts idle and
 * must be told to connect (see {@link #connect(String, int)} on a client
 * transport).</p>
 */
public class ViewerConnection extends LoopRunner {

    /** Pause between checks for a new transport while disconnected. */
    private static final int DISCONNECTED_SLEEP_MS = 50;

    /**
     * Pause between reads while connected. The read itself waits for data, so a
     * longer pause would only let the socket buffer fill up and stall the host.
     */
    private static final int CONNECTED_SLEEP_MS = 1;

    /** Most bytes taken from the socket in one read. */
    private static final int READ_BUFFER_SIZE = 128 * 1024;

    private final byte[] readBuffer = new byte[READ_BUFFER_SIZE];

    private final TransportSource transportSource;
    private final ViewerMemory memory = ViewerMemory.getInstance();

    private Transmitter sender;
    private Receiver receiver;

    /** The connection the current session belongs to. */
    private volatile Transport sessionTransport;

    /** Tile rectangles received in the current frame (reset on FRM). */
    private final List<Rectangle> frameRegions = new ArrayList<>();

    /** Host's native screen resolution (from {@code RES}). */
    private int nativeWidth = 0;
    private int nativeHeight = 0;

    /** Displayed desktop image resolution (from {@code DSP}). */
    private int displayWidth = 0;
    private int displayHeight = 0;

    /** Tile data bytes received in the current frame (reset on {@code FRM}). */
    private long frameBytes = 0;

    public ViewerConnection(TransportSource transportSource) {
        super("viewer-connection", DISCONNECTED_SLEEP_MS);
        this.transportSource = transportSource;
    }

    @Override
    protected void tick() {
        Transport transport = transportSource.current();
        if (transport == null || transport.isClosed()) {
            sleepMs.set(DISCONNECTED_SLEEP_MS);
            resetSession();
            return;
        }

        sleepMs.set(CONNECTED_SLEEP_MS);
        ensureSession(transport);
        readIncoming(transport);
    }

    private void resetSession() {
        sender = null;
        receiver = null;
    }

    /**
     * Initializes the receiver/transmitter once a transport is available, then
     * immediately asks for a full frame and starts streaming.
     *
     * <p>{@code DUMP} and {@code AUTO} are independent on the sender: DUMP sends
     * RES/DSP/TILE, a full frame and CUR without touching {@code autoSend};
     * AUTO only flips {@code autoSend}. Sending both means the first frame
     * arrives even if no tile changes for a while, and streaming is already on
     * by then. Runs on every fresh session, so reconnects behave like connects.</p>
     */
    private void ensureSession(Transport transport) {
        if (receiver != null && sessionTransport == transport) {
            return;
        }
        // Forget what the previous connection left unfinished.
        memory.getPendingTiles().clear();
        memory.getTilesInFrame().set(0);
        frameBytes = 0;
        frameRegions.clear();

        sessionTransport = transport;
        receiver = new Receiver();
        sender = new Transmitter(transport.getOutputStream());
        receiver.setMessageDispatcher(this::onMessage);
        try {
            sender.sendAuto();
            sender.sendDump();
        } catch (IOException e) {
            transport.close();
            resetSession();
        }
    }

    /**
     * Waits for the next bytes from the host and dispatches them.
     *
     * <p>Blocks while the host is silent. Closing the transport (reconnect,
     * {@link HostWatchdog}, failed send) ends the wait with an exception.</p>
     */
    private void readIncoming(Transport transport) {
        // A failed send on another thread may reset the session during the read.
        Receiver session = receiver;
        if (session == null) {
            return;
        }
        try {
            int read = transport.getInputStream().read(readBuffer);
            if (read == -1) {
                // Host closed the connection: drop the session now, not on the next tick.
                transport.close();
                resetSession();
                return;
            }
            memory.getLastPeerBytesMs().set(System.currentTimeMillis());
            session.accept(Arrays.copyOf(readBuffer, read));
        } catch (IOException e) {
            transport.close();
            resetSession();
        }
    }

    private void onMessage(Message message) {
        if (message instanceof Message.Resolution r) {
            nativeWidth = r.x();
            nativeHeight = r.y();
            memory.getNativeWidth().set(r.x());
            memory.getNativeHeight().set(r.y());
        } else if (message instanceof Message.Desktop d) {
            displayWidth = d.x();
            displayHeight = d.y();
            memory.getDisplayWidth().set(d.x());
            memory.getDisplayHeight().set(d.y());
        } else if (message instanceof Message.SubImage img) {
            memory.getPendingTiles().add(img);
            memory.getTilesInFrame().incrementAndGet();
            frameBytes += img.data().length;
            frameRegions.add(new Rectangle(img.x(), img.y(), img.w(), img.h()));
        } else if (message instanceof Message.FrameEnd) {
            memory.getLastFrameTiles().set(memory.getTilesInFrame().getAndSet(0));
            memory.getLastFrameTotalTiles().set(totalTileCount(memory));
            memory.getFrameVersion().incrementAndGet();
            memory.getLastFrameBytes().set(frameBytes);
            frameBytes = 0;
            memory.getLastUpdatedRegions().set(List.copyOf(frameRegions));
            memory.getLastFrameCompletedMs().set(System.currentTimeMillis());
            frameRegions.clear();
        } else if (message instanceof Message.TileSize t) {
            memory.getTileSize().set(t.size());
        } else if (message instanceof Message.Cursor c) {
            memory.getCursorX().set(c.x());
            memory.getCursorY().set(c.y());
        } else if (message instanceof Message.Debug d) {
            // No Swing here: park the report, let the UI pick it up.
            memory.getDebugText().set(d.text());
            memory.getDebugVersion().incrementAndGet();
            System.out.println(d.text());
        }
        // Message.Pong needs no handling beyond the incoming-bytes stamp that
        // readIncoming already does.
    }

    /**
     * Total tiles in the grid for the current display dimensions and tile size.
     * Captured at frame-boundary time so the update-% denominator always matches
     * the frame whose tiles were just counted.
     */
    private int totalTileCount(ViewerMemory memory) {
        int tile = memory.getTileSize().get();
        if (tile <= 0 || displayWidth <= 0 || displayHeight <= 0) {
            return 0;
        }
        int cols = (displayWidth + tile - 1) / tile;
        int rows = (displayHeight + tile - 1) / tile;
        return cols * rows;
    }

    /** Sends a {@code DUMP} command (request a single pack of information). */
    public void sendDump() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendDump();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code DEBUG} command (request the sender's diagnostics report). */
    public void sendDebug() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendDebug();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends an {@code AUTO} command (start automatic streaming). */
    public void sendAuto() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendAuto();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /**
     * Sends a {@code MOVE} command. The given coordinates are in the viewer's
     * display space and are scaled to the host's native resolution.
     */
    public void sendMove(int displayX, int displayY) {
        if (sender == null) {
            return;
        }
        int nativeX = scale(displayX, displayWidth, nativeWidth);
        int nativeY = scale(displayY, displayHeight, nativeHeight);
        try {
            sender.sendMove(nativeX, nativeY);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code LEFT:DOWN} command. */
    public void sendLeftDown() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendLeftDown();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code LEFT:UP} command. */
    public void sendLeftUp() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendLeftUp();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code RGHT:DOWN} command. */
    public void sendRightDown() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendRightDown();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code RGHT:UP} command. */
    public void sendRightUp() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendRightUp();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code VKEY:DOWN:{VK}} command. */
    public void sendKeyDown(int vk) {
        if (sender == null) {
            return;
        }
        try {
            sender.sendKeyDown(vk);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code VKEY:UP:{VK}} command. */
    public void sendKeyUp(int vk) {
        if (sender == null) {
            return;
        }
        try {
            sender.sendKeyUp(vk);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code VKEY:PRSS:{VK}} command. */
    public void sendKeyPress(int vk) {
        if (sender == null) {
            return;
        }
        try {
            sender.sendKeyPress(vk);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SCRL{amount}} command (mouse wheel scroll). */
    public void sendScroll(int amount) {
        if (sender == null) {
            return;
        }
        try {
            sender.sendScroll(amount);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETTILE{size}} command (request tile size change). */
    public void sendSetTileSize(int size) {
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetTileSize(size);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETCODEC{codec}} command (request codec change). */
    public void sendSetCodec(pl.perigee.voir.protocol.Command.Codec codec) {
        memory.getCodec().set(codec);
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetCodec(codec);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETTHREADS{n}} command (request worker-thread count change). */
    public void sendSetThreads(int n) {
        memory.getWorkerThreads().set(n);
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetThreads(n);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETQUALITY{n}} command (request JPEG quality change). */
    public void sendSetQuality(int quality) {
        memory.getCompressionQuality().set(quality);
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetQuality(quality);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETHARVEST{ms}} command (request harvest interval change). */
    public void sendSetHarvestInterval(int ms) {
        memory.getHarvestIntervalMs().set(ms);
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetHarvestInterval(ms);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETCOMPRESS{ms}} command (request compression interval change). */
    public void sendSetCompressInterval(int ms) {
        memory.getCompressionIntervalMs().set(ms);
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetCompressInterval(ms);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETCURSOR{ms}} command (request cursor tracking interval change). */
    public void sendSetCursorInterval(int ms) {
        memory.getCursorIntervalMs().set(ms);
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetCursorInterval(ms);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETSEND{ms}} command (request sender send interval change). */
    public void sendSetSendInterval(int ms) {
        memory.getSendIntervalMs().set(ms);
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetSendInterval(ms);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code SETSUPERKEY{WIN|MAC|AUTO}} command (request super-key mapping change). */
    public void sendSetSuperKey(SuperKeyType type) {
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetSuperKey(type);
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Scales a display-space coordinate to native-space. */
    private int scale(int value, int fromSize, int toSize) {
        if (fromSize <= 0 || toSize <= 0) {
            return value;
        }
        return (int) Math.round((double) value * toSize / fromSize);
    }

    /** Whether a connection is currently established. */
    public boolean isConnected() {
        Transport transport = transportSource.current();
        return transport != null && !transport.isClosed();
    }

    /** Sends a {@code NOOP} command (no-op / heartbeat). */
    public void sendNoop() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendNoop();
        } catch (IOException e) {
            closeTransport();
        }
    }

    /** Sends a {@code STOP} command (stop automatic streaming). */
    public void sendStop() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendStop();
        } catch (IOException e) {
            closeTransport();
        }
    }

    private void closeTransport() {
        // Not the current transport: it may already be the next connection.
        Transport transport = sessionTransport;
        if (transport != null) {
            transport.close();
        }
        resetSession();
        System.out.println("Disconnected from host.");
    }
}
