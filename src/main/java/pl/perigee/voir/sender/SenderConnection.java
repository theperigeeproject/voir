package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Command;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.protocol.SuperKeyType;
import pl.perigee.voir.transport.Transport;
import pl.perigee.voir.transport.TransportSource;
import pl.perigee.voir.Diagnostics;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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

    /** When true, remote input (move / buttons / scroll / keys) is ignored. */
    private final boolean forceReadOnly;

    private Receiver receiver;
    private Transmitter transmitter;

    /** The connection the current session belongs to. */
    private Transport sessionTransport;

    /** Key codes already reported as unpressable, so a held bad key logs once. */
    private final Set<Integer> badKeyCodes = ConcurrentHashMap.newKeySet();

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
        this(transportSource, new RobotInputExecutor(), false);
    }

    /** Sender role with an explicit force-read-only flag. */
    public SenderConnection(TransportSource transportSource, boolean forceReadOnly) {
        this(transportSource, new RobotInputExecutor(), forceReadOnly);
    }

    /** Test seam: inject an input executor (e.g. a fake for headless tests). */
    public SenderConnection(TransportSource transportSource, InputExecutor input) {
        this(transportSource, input, false);
    }

    public SenderConnection(TransportSource transportSource, InputExecutor input,
                            boolean forceReadOnly) {
        super("sender-connection", 50);
        this.transportSource = transportSource;
        this.input = input;
        this.forceReadOnly = forceReadOnly;
    }

    @Override
    protected void tick() {
        sleepMs.set(memory.getSendIntervalMs().get());

        Transport transport = transportSource.current();
        boolean connected = transport != null && !transport.isClosed();
        memory.getClientConnected().set(connected);
        if (!connected) {
            resetSession();
            return;
        }
        if (transport != sessionTransport) {
            // May have been replaced since the last tick, without a gap to notice.
            resetSession();
            sessionTransport = transport;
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
                // Peer closed mid-read: drop the session NOW. Waiting for the
                // next tick leaves a dead transmitter published to the other loops.
                dropSession(transport, "peer closed the connection");
                return;
            }
            if (read <= 0) {
                return;
            }
            if (receiver == null) {
                receiver = new Receiver();
                transmitter = new Transmitter(transport.getOutputStream());
                memory.getTransmitter().set(transmitter);
                receiver.setCommandDispatcher(this::onCommand);
            }
            memory.getLastPeerBytesMs().set(System.currentTimeMillis());
            // Feed the ACTUAL read count. `available` can over-report, and the
            // trailing zeros corrupt the frame stream ("invalid key code" noise).
            receiver.accept(read == buf.length ? buf : Arrays.copyOf(buf, read));
        } catch (IOException e) {
            dropSession(transport, "read failed: " + e.getMessage());
        }
    }

    /** Tears the session down immediately and closes the transport. */
    private void dropSession(Transport transport, String reason) {
        if (transport != null) {
            transport.close();
        }
        resetSession();
        System.out.println("Viewer disconnected (" + reason + ").");
    }

    private void onCommand(Command command) {
        if (forceReadOnly && isInputCommand(command)) {
            return; // force read-only: remote input is ignored, control still works
        }
        if (command instanceof Command.Dump) {
            sendDump();
        } else if (command instanceof Command.Debug) {
            sendDebugReport();
        } else if (command instanceof Command.Noop) {
            sendPong();
        } else if (command instanceof Command.Auto) {
            memory.getAutoSend().set(true);
        } else if (command instanceof Command.Stop) {
            memory.getAutoSend().set(false);
        } else if (command instanceof Command.Move m) {
            runInput("MOVE", () -> input.mouseMove(m.x(), m.y()));
        } else if (command instanceof Command.MouseButton b) {
            int mask = b.button() == Command.Button.LEFT
                    ? InputEvent.BUTTON1_DOWN_MASK : InputEvent.BUTTON3_DOWN_MASK;
            if (b.down()) {
                runInput("MOUSE", () -> input.mousePress(mask));
            } else {
                runInput("MOUSE", () -> input.mouseRelease(mask));
            }
        } else if (command instanceof Command.Scroll s) {
            runInput("SCROLL", () -> input.mouseWheel(s.amount()));
        } else if (command instanceof Command.SetTileSize t) {
            // Only accept tile sizes from the canonical enumeration; ignore the rest.
            if (pl.perigee.voir.protocol.TileSize.isValid(t.size())) {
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
        } else if (command instanceof Command.SetSendInterval sd) {
            memory.getSendIntervalMs().set(clampInterval(sd.ms()));
        } else if (command instanceof Command.SetCodec c) {
            memory.getCodecType().set(switch (c.codec()) {
                case JPG -> Protocol.TYPE_JPG;
                case PNG -> Protocol.TYPE_PNG;
                case MIXED_SIZE -> Protocol.TYPE_MIXED_SIZE;
                case MIXED_TIME -> Protocol.TYPE_MIXED_TIME;
            });
        } else if (command instanceof Command.SetSuperKey s) {
            memory.getSuperKeyType().set(s.type());
        } else if (command instanceof Command.Key k) {
            int vk = resolveSuperKey(k.vk());
            switch (k.action()) {
                case DOWN:
                    runInput("KEY " + vk, () -> input.keyPress(vk));
                    break;
                case UP:
                    runInput("KEY " + vk, () -> input.keyRelease(vk));
                    break;
                case PRESS:
                    runInput("KEY " + vk, () -> {
                        input.keyPress(vk);
                        input.keyRelease(vk);
                    });
                    break;
            }
        }
        // Unknown command: ignore.
    }

    /** Input commands are MOVE, mouse buttons, scroll and keys — everything else is control. */
    private static boolean isInputCommand(Command command) {
        return command instanceof Command.Move
                || command instanceof Command.MouseButton
                || command instanceof Command.Scroll
                || command instanceof Command.Key;
    }

    /**
     * Runs a single input action, swallowing a bad key code or an unpressable
     * button. Letting it escape would abort the rest of the tick — including the
     * frame send — so one held VK_UNDEFINED would freeze the stream.
     */
    private void runInput(String what, Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException e) {
            // Log a given key code once; a held key repeats every tick.
            boolean first = what.startsWith("KEY ")
                    ? badKeyCodes.add(parseKeyCode(what))
                    : true;
            if (first) {
                System.out.println("Input '" + what + "' rejected by the OS: " + e.getMessage());
            }
        }
    }

    /** Extracts the numeric key code from a "KEY {vk}" label. */
    private static int parseKeyCode(String what) {
        try {
            return Integer.parseInt(what.substring(4));
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /**
     * Answers a {@code NOOP} heartbeat with {@code PONG}.
     *
     * <p>The host is otherwise silent while the screen is still (cursor dedup,
     * no dirty tiles), so without this reply the viewer cannot tell a quiet host
     * from a dead one.</p>
     */
    private void sendPong() {
        if (transmitter == null) {
            return;
        }
        memory.acquireTransmitting();
        try {
            transmitter.sendPong();
        } catch (IOException e) {
            dropSession(sessionTransport, "pong send failed");
        } finally {
            memory.releaseTransmitting();
        }
    }

    /** Sends the current diagnostics report back to the viewer. */    private void sendDebugReport() {
        String report = Diagnostics.build();
        System.out.print(report);
        if (transmitter == null) {
            return;
        }
        memory.acquireTransmitting();
        try {
            transmitter.sendDebug(report);
        } catch (IOException e) {
            dropSession(sessionTransport, "debug send failed");
        } finally {
            memory.releaseTransmitting();
        }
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
            if (transmitter == null) {
                return; // The frame could not be sent and the session is gone.
            }
            transmitter.sendCursor(memory.getMouseX().get(), memory.getMouseY().get());
        } catch (IOException e) {
            closeTransport();
        }
    }

    private void sendResolutionIfChanged() {
        if (transmitter == null) {
            return;
        }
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
        if (transmitter == null) {
            return;
        }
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
        if (transmitter == null) {
            return;
        }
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
     * Sends only the tiles that changed since the last <em>sent</em> frame
     * (dirty-rectangle streaming), including changes from frames superseded in
     * between. Unchanged tiles are omitted entirely; the viewer retains its
     * previous tile data for those regions.
     */
    private void sendLatestFrame() {
        FrameData frame = memory.getFrame().get();
        if (transmitter == null || frame == null || frame.generation == lastSentGeneration) {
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
                    if (frame.tileGenerations[idx] <= lastSentGeneration) {
                        continue;
                    }
                    transmitter.sendSubImage(x, y, w, h, frame.types[idx], frame.buffers[idx]);
                }
            }
            transmitter.sendFrameEnd();
            lastSentGeneration = frame.generation;
        } catch (IOException e) {
            closeTransport();
        } finally {
            memory.releaseTransmitting();
        }
    }

    /**
     * Sends every tile regardless of change state (full frame).
     *
     * <p>Records the generation it streamed, so the AUTO path does not
     * immediately resend the same changed tiles on the very next tick.</p>
     */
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
            lastSentGeneration = frame.generation;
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
        dropSession(sessionTransport, "send failed");
    }
}
