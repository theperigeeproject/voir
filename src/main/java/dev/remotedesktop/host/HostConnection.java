package dev.remotedesktop.host;

import dev.remotedesktop.protocol.Command;
import dev.remotedesktop.protocol.Protocol;
import dev.remotedesktop.transport.Transport;
import dev.remotedesktop.transport.TransportSource;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.io.IOException;
import java.io.InputStream;

/**
 * Host-side functional role: shares the screen and executes input.
 *
 * <p>Consumes a {@link TransportSource} (server or client — it does not care),
 * reads incoming viewer commands, and streams screen data back. When the
 * connection drops, it simply waits for the next one.</p>
 */
public final class HostConnection extends HostLoopRunner {

    private final TransportSource transportSource;
    private final Robot robot;

    private HostReceiver receiver;
    private HostSender sender;

    /** Whether automatic streaming is enabled. */
    private boolean autoSend = false;

    /** Generation of the last frame sent (to avoid resending unchanged frames). */
    private long lastSentGeneration = -1;

    /** Last sent cursor position (to avoid resending unchanged cursor). */
    private int lastSentCursorX = -1;
    private int lastSentCursorY = -1;

    /** Last sent resolution/desktop dimensions. */
    private int lastSentResX = -1;
    private int lastSentResY = -1;
    private int lastSentDspX = -1;
    private int lastSentDspY = -1;

    public HostConnection(TransportSource transportSource) {
        super(50);
        this.transportSource = transportSource;
        try {
            this.robot = new Robot();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize HostConnection", e);
        }
    }

    @Override
    protected void tick() {
        Transport transport = transportSource.current();
        if (transport == null || transport.isClosed()) {
            resetSession();
            return;
        }

        readIncoming(transport);

        if (autoSend) {
            sendResolutionIfChanged();
            sendDesktopResolutionIfChanged();
            sendLatestFrame();
            sendCursorIfChanged();
        }
    }

    private void resetSession() {
        receiver = null;
        sender = null;
        autoSend = false;
        lastSentGeneration = -1;
        lastSentCursorX = -1;
        lastSentCursorY = -1;
        lastSentResX = -1;
        lastSentResY = -1;
        lastSentDspX = -1;
        lastSentDspY = -1;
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
                receiver = new HostReceiver();
                sender = new HostSender(transport.getOutputStream());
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
            autoSend = true;
        } else if (command instanceof Command.Stop) {
            autoSend = false;
        } else if (command instanceof Command.Move m) {
            robot.mouseMove(m.x(), m.y());
        } else if (command instanceof Command.MouseButton b) {
            int mask = b.button() == Command.Button.LEFT
                    ? InputEvent.BUTTON1_DOWN_MASK : InputEvent.BUTTON3_DOWN_MASK;
            if (b.down()) {
                robot.mousePress(mask);
            } else {
                robot.mouseRelease(mask);
            }
        } else if (command instanceof Command.Scroll s) {
            robot.mouseWheel(s.amount());
        } else if (command instanceof Command.SetTileSize t) {
            memory.getTileSize().set(t.size());
        } else if (command instanceof Command.SetCodec c) {
            memory.getCodecType().set(switch (c.codec()) {
                case JPG -> Protocol.TYPE_JPG;
                case PNG -> Protocol.TYPE_PNG;
                case MIXED -> Protocol.TYPE_MIXED;
            });
        } else if (command instanceof Command.Key k) {
            switch (k.action()) {
                case DOWN:
                    robot.keyPress(k.vk());
                    break;
                case UP:
                    robot.keyRelease(k.vk());
                    break;
                case PRESS:
                    robot.keyPress(k.vk());
                    robot.keyRelease(k.vk());
                    break;
            }
        }
        // Unknown command: ignore.
    }

    private void sendDump() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendResolution(memory.getScreenX().get(), memory.getScreenY().get());
            sender.sendDesktopResolution(memory.getOutputWidth().get(), memory.getOutputHeight().get());
            sender.sendTileSize(memory.getTileSize().get());
            sendFullFrame();
            sender.sendCursor(memory.getMouseX().get(), memory.getMouseY().get());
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
            sender.sendResolution(x, y);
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
            sender.sendDesktopResolution(x, y);
            lastSentDspX = x;
            lastSentDspY = y;
        } catch (IOException e) {
            closeTransport();
        }
    }

    private void sendCursorIfChanged() {
        int x = memory.getMouseX().get();
        int y = memory.getMouseY().get();
        if (x == lastSentCursorX && y == lastSentCursorY) {
            return;
        }
        try {
            sender.sendCursor(x, y);
            lastSentCursorX = x;
            lastSentCursorY = y;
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
        try {
            memory.getTransmitting().set(true);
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
                    sender.sendSubImage(x, y, w, h, frame.types[idx], frame.buffers[idx]);
                }
            }
            sender.sendFrameEnd();
            lastSentGeneration = generation;
        } catch (IOException e) {
            closeTransport();
        } finally {
            memory.getTransmitting().set(false);
        }
    }

    /** Sends every tile regardless of change state (full frame). */
    private void sendFullFrame() {
        FrameData frame = memory.getFrame().get();
        if (frame == null) {
            return;
        }
        try {
            memory.getTransmitting().set(true);
            for (int r = 0; r < frame.rows; r++) {
                int y = r * frame.tileSize;
                int h = Math.min(frame.tileSize, frame.height - y);
                for (int c = 0; c < frame.cols; c++) {
                    int x = c * frame.tileSize;
                    int w = Math.min(frame.tileSize, frame.width - x);
                    int idx = r * frame.cols + c;
                    sender.sendSubImage(x, y, w, h, frame.types[idx], frame.buffers[idx]);
                }
            }
            sender.sendFrameEnd();
        } catch (IOException e) {
            closeTransport();
        } finally {
            memory.getTransmitting().set(false);
        }
    }

    private void closeTransport() {
        Transport transport = transportSource.current();
        if (transport != null) {
            transport.close();
        }
        System.out.println("Viewer disconnected.");
    }
}
