package dev.remotedesktop.sender;

import dev.remotedesktop.protocol.Command;
import dev.remotedesktop.protocol.Protocol;
import dev.remotedesktop.protocol.SuperKeyType;
import dev.remotedesktop.transport.Transport;
import dev.remotedesktop.transport.TransportSource;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.io.InputStream;

/**
 * Sender-side functional role: shares the screen and executes input.
 *
 * <p>Consumes a {@link TransportSource} (server or client — it does not care),
 * reads incoming viewer commands, and streams screen data back. When the
 * connection drops, it simply waits for the next one.</p>
 */
public final class SenderConnection extends SenderLoopRunner {

    private final TransportSource transportSource;
    private final InputExecutor input;

    private Receiver receiver;
    private Transmitter transmitter;

    /** Generation of the last frame sent (to avoid resending unchanged frames). */
    private long lastSentGeneration = -1;

    /** Last sent resolution/desktop dimensions. */
    private int lastSentResX = -1;
    private int lastSentResY = -1;
    private int lastSentDspX = -1;
    private int lastSentDspY = -1;

    /** Last sent tile size (to keep the viewer's grid math in sync). */
    private int lastSentTileSize = -1;

    public SenderConnection(TransportSource transportSource) {
        this(transportSource, new RobotInputExecutor());
    }

    /** Test seam: inject an input executor (e.g. a fake for headless tests). */
    public SenderConnection(TransportSource transportSource, InputExecutor input) {
        super(50);
        this.transportSource = transportSource;
        this.input = input;
    }

    @Override
    protected void tick() {
        Transport transport = transportSource.current();
        boolean connected = transport != null && !transport.isClosed();
        memory.getClientConnected().set(connected);
        if (!connected) {
            resetSession();
            return;
        }

        readIncoming(transport);

        if (memory.getAutoSend().get()) {
            sendResolutionIfChanged();
            sendDesktopResolutionIfChanged();
            sendTileSizeIfChanged();
            sendLatestFrame();
        }
    }

    private void resetSession() {
        receiver = null;
        transmitter = null;
        memory.getAutoSend().set(false);
        memory.getTransmitter().set(null);
        lastSentGeneration = -1;
        lastSentResX = -1;
        lastSentResY = -1;
        lastSentDspX = -1;
        lastSentDspY = -1;
        lastSentTileSize = -1;
    }

    private void readIncoming(Transport transport) {
        try {
            InputStream in = transport.getInputStream();
            int available = in.available();
            if (available <= 0) {
                return;
            }
            byte[] buf = new byte[available];
            int read = in.read(buf);
            if (read == -1) {
                transport.close();
                return;
            }
            if (receiver == null) {
                receiver = new Receiver();
                transmitter = new Transmitter(transport.getOutputStream());
                memory.getTransmitter().set(transmitter);
                receiver.setCommandDispatcher(this::onCommand);
            }
            receiver.accept(buf);
        } catch (IOException e) {
            transport.close();
        }
    }

    private void onCommand(Command command) {
        if (command instanceof Command.Dump) {
            sendDump();
        } else if (command instanceof Command.Auto) {
            memory.getAutoSend().set(true);
        } else if (command instanceof Command.Stop) {
            memory.getAutoSend().set(false);
        } else if (command instanceof Command.Move m) {
            input.mouseMove(m.x(), m.y());
        } else if (command instanceof Command.MouseButton b) {
            int mask = b.button() == Command.Button.LEFT
                    ? InputEvent.BUTTON1_DOWN_MASK : InputEvent.BUTTON3_DOWN_MASK;
            if (b.down()) {
                input.mousePress(mask);
            } else {
                input.mouseRelease(mask);
            }
        } else if (command instanceof Command.Scroll s) {
            input.mouseWheel(s.amount());
        } else if (command instanceof Command.SetTileSize t) {
            // Only accept tile sizes from the canonical enumeration; ignore the rest.
            if (dev.remotedesktop.protocol.TileSize.isValid(t.size())) {
                memory.getTileSize().set(t.size());
            }
        } else if (command instanceof Command.SetThreads th) {
            // Clamp to a sane positive range.
            memory.getWorkerThreads().set(Math.max(1, Math.min(256, th.n())));
        } else if (command instanceof Command.SetQuality q) {
            memory.getCompressionQuality().set(Math.max(1, Math.min(100, q.quality())));
        } else if (command instanceof Command.SetHarvestInterval h) {
            memory.getHarvestIntervalMs().set(clampInterval(h.ms()));
        } else if (command instanceof Command.SetCompressInterval c) {
            memory.getCompressionIntervalMs().set(clampInterval(c.ms()));
        } else if (command instanceof Command.SetCursorInterval cu) {
            memory.getCursorIntervalMs().set(clampInterval(cu.ms()));
        } else if (command instanceof Command.SetCodec c) {
            memory.getCodecType().set(switch (c.codec()) {
                case JPG -> Protocol.TYPE_JPG;
                case PNG -> Protocol.TYPE_PNG;
                case MIXED -> Protocol.TYPE_MIXED;
            });
        } else if (command instanceof Command.SetSuperKey s) {
            memory.getSuperKeyType().set(s.type());
        } else if (command instanceof Command.Key k) {
            int vk = resolveSuperKey(k.vk());
            switch (k.action()) {
                case DOWN:
                    input.keyPress(vk);
                    break;
                case UP:
                    input.keyRelease(vk);
                    break;
                case PRESS:
                    input.keyPress(vk);
                    input.keyRelease(vk);
                    break;
            }
        }
        // Unknown command: ignore.
    }

    private void sendDump() {
        if (transmitter == null) {
            return;
        }
        try {
            transmitter.sendResolution(memory.getScreenX().get(), memory.getScreenY().get());
            transmitter.sendDesktopResolution(memory.getOutputWidth().get(), memory.getOutputHeight().get());
            FrameData frame = memory.getFrame().get();
            transmitter.sendTileSize(frame != null ? frame.tileSize : memory.getTileSize().get());
            sendFullFrame();
            transmitter.sendCursor(memory.getMouseX().get(), memory.getMouseY().get());
        } catch (IOException e) {
            closeTransport();
        }
    }

    private void sendResolutionIfChanged() {
        int x = memory.getScreenX().get();
        int y = memory.getScreenY().get();
        if (x == lastSentResX && y == lastSentResY) {
            return;
        }
        try {
            transmitter.sendResolution(x, y);
            lastSentResX = x;
            lastSentResY = y;
        } catch (IOException e) {
            closeTransport();
        }
    }

    private void sendDesktopResolutionIfChanged() {
        int x = memory.getOutputWidth().get();
        int y = memory.getOutputHeight().get();
        if (x == lastSentDspX && y == lastSentDspY) {
            return;
        }
        try {
            transmitter.sendDesktopResolution(x, y);
            lastSentDspX = x;
            lastSentDspY = y;
        } catch (IOException e) {
            closeTransport();
        }
    }

    private void sendTileSizeIfChanged() {
        // Advertise the tile size of the frame we are actually streaming, not
        // the (possibly newer) requested size. The compressor re-tiles on its
        // own cadence, so memory.getTileSize() can race ahead of the frame and
        // make the viewer compute the update % against the wrong grid.
        FrameData frame = memory.getFrame().get();
        int size = frame != null ? frame.tileSize : memory.getTileSize().get();
        if (size == lastSentTileSize) {
            return;
        }
        try {
            transmitter.sendTileSize(size);
            lastSentTileSize = size;
        } catch (IOException e) {
            closeTransport();
        }
    }

    /**
     * Sends only the tiles that changed since the last frame (dirty-rectangle
     * streaming). Unchanged tiles are omitted entirely; the viewer retains its
     * previous tile data for those regions.
     */
    private void sendLatestFrame() {
        long generation = memory.getGeneration().get();
        if (generation == lastSentGeneration) {
            return;
        }
        FrameData frame = memory.getFrame().get();
        if (frame == null) {
            return;
        }
        memory.acquireTransmitting();
        try {
            for (int r = 0; r < frame.rows; r++) {
                int y = r * frame.tileSize;
                int h = Math.min(frame.tileSize, frame.height - y);
                for (int c = 0; c < frame.cols; c++) {
                    int x = c * frame.tileSize;
                    int w = Math.min(frame.tileSize, frame.width - x);
                    int idx = r * frame.cols + c;
                    if (!frame.changed[idx]) {
                        continue;
                    }
                    transmitter.sendSubImage(x, y, w, h, frame.types[idx], frame.buffers[idx]);
                }
            }
            transmitter.sendFrameEnd();
            lastSentGeneration = generation;
        } catch (IOException e) {
            closeTransport();
        } finally {
            memory.releaseTransmitting();
        }
    }

    /** Sends every tile regardless of change state (full frame). */
    private void sendFullFrame() {
        FrameData frame = memory.getFrame().get();
        if (frame == null) {
            return;
        }
        memory.acquireTransmitting();
        try {
            for (int r = 0; r < frame.rows; r++) {
                int y = r * frame.tileSize;
                int h = Math.min(frame.tileSize, frame.height - y);
                for (int c = 0; c < frame.cols; c++) {
                    int x = c * frame.tileSize;
                    int w = Math.min(frame.tileSize, frame.width - x);
                    int idx = r * frame.cols + c;
                    transmitter.sendSubImage(x, y, w, h, frame.types[idx], frame.buffers[idx]);
                }
            }
            transmitter.sendFrameEnd();
        } catch (IOException e) {
            closeTransport();
        } finally {
            memory.releaseTransmitting();
        }
    }

    /** Clamps an interval value to the supported 1..10000 ms range. */
    private static int clampInterval(int ms) {
        return Math.max(1, Math.min(10000, ms));
    }

    /**
     * Maps an incoming super-key code ({@code VK_META} or {@code VK_WINDOWS})
     * to the concrete key the sender should emit, per the configured
     * {@link SuperKeyType}. Non-super keys pass through unchanged.
     */
    private int resolveSuperKey(int vk) {
        if (vk != KeyEvent.VK_META && vk != KeyEvent.VK_WINDOWS) {
            return vk;
        }
        SuperKeyType type = memory.getSuperKeyType().get().resolve();
        return type == SuperKeyType.MAC ? KeyEvent.VK_META : KeyEvent.VK_WINDOWS;
    }

    private void closeTransport() {
        Transport transport = transportSource.current();
        if (transport != null) {
            transport.close();
        }
        System.out.println("Viewer disconnected.");
    }
}
