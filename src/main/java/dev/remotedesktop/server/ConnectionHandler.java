package dev.remotedesktop.server;

import dev.remotedesktop.protocol.Command;
import dev.remotedesktop.protocol.Protocol;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * Handles a single incoming client connection at a time.
 *
 * <p>Listens on a configurable port (default 5069). Reads incoming commands
 * and sends screen data back. When the connection breaks, it returns to
 * listening for a new one.</p>
 */
public final class ConnectionHandler extends ServerLoopRunner {

    public static final int DEFAULT_PORT = 5069;

    private final int port;
    private final ServerSocket serverSocket;
    private final Robot robot;

    private Socket clientSocket;
    private ServerReceiver receiver;
    private ServerSender sender;

    /** Whether automatic streaming is enabled. */
    private boolean autoSend = false;

    /** Timestamp of the last frame sent (to avoid resending unchanged frames). */
    private long lastSentTimestamp = 0;

    /** Last sent cursor position (to avoid resending unchanged cursor). */
    private int lastSentCursorX = -1;
    private int lastSentCursorY = -1;

    /** Last sent resolution/desktop dimensions. */
    private int lastSentResX = -1;
    private int lastSentResY = -1;
    private int lastSentDspX = -1;
    private int lastSentDspY = -1;

    public ConnectionHandler() {
        this(DEFAULT_PORT);
    }

    public ConnectionHandler(int port) {
        super(50);
        this.port = port;
        try {
            this.serverSocket = new ServerSocket(port);
            this.robot = new Robot();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize ConnectionHandler", e);
        }
    }

    @Override
    protected void tick() {
        if (clientSocket == null || clientSocket.isClosed()) {
            acceptClient();
            return;
        }

        readIncoming();

        if (autoSend) {
            sendResolutionIfChanged();
            sendDesktopResolutionIfChanged();
            sendLatestFrame();
            sendCursorIfChanged();
        }
    }

    private void acceptClient() {
        try {
            clientSocket = serverSocket.accept();
            receiver = new ServerReceiver();
            sender = new ServerSender(clientSocket.getOutputStream());
            receiver.setCommandDispatcher(this::onCommand);
            autoSend = false;
            lastSentTimestamp = 0;
            lastSentCursorX = -1;
            lastSentCursorY = -1;
            lastSentResX = -1;
            lastSentResY = -1;
            lastSentDspX = -1;
            lastSentDspY = -1;
            System.out.println("Client connected: " + clientSocket.getInetAddress());
        } catch (IOException e) {
            handleException(e);
        }
    }

    private void readIncoming() {
        try {
            InputStream in = clientSocket.getInputStream();
            int available = in.available();
            if (available <= 0) {
                return;
            }
            byte[] buf = new byte[available];
            int read = in.read(buf);
            if (read == -1) {
                closeClient();
                return;
            }
            receiver.accept(buf);
        } catch (IOException e) {
            closeClient();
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
        try {
            sender.sendResolution(memory.getScreenX().get(), memory.getScreenY().get());
            sender.sendDesktopResolution(memory.getOutputWidth().get(), memory.getOutputHeight().get());
            sender.sendTileSize(memory.getTileSize().get());
            sendFullFrame();
            sender.sendCursor(memory.getMouseX().get(), memory.getMouseY().get());
        } catch (IOException e) {
            closeClient();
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
            closeClient();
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
            closeClient();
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
            closeClient();
        }
    }

    /**
     * Sends only the tiles that changed since the last frame (dirty-rectangle
     * streaming). Unchanged tiles are omitted entirely; the client retains its
     * previous tile data for those regions.
     */
    private void sendLatestFrame() {
        long ts = memory.getHarvestTimestamp().get();
        if (ts == lastSentTimestamp) {
            return;
        }
        byte[][] buffers = memory.getTileBuffers().get();
        if (buffers == null) {
            return;
        }
        boolean[] changed = memory.getTileChanged().get();
        int[] types = memory.getTileTypes().get();
        int cols = memory.getTileCols().get();
        int rows = memory.getTileRows().get();
        int outW = memory.getOutputWidth().get();
        int outH = memory.getOutputHeight().get();
        int tileSize = memory.getTileSize().get();
        try {
            for (int r = 0; r < rows; r++) {
                int y = r * tileSize;
                int h = Math.min(tileSize, outH - y);
                for (int c = 0; c < cols; c++) {
                    int x = c * tileSize;
                    int w = Math.min(tileSize, outW - x);
                    int idx = r * cols + c;
                    if (changed != null && !changed[idx]) {
                        continue;
                    }
                    int type = (types != null && types.length > idx) ? types[idx] : Protocol.TYPE_JPG;
                    sender.sendSubImage(x, y, w, h, type, buffers[idx]);
                }
            }
            sender.sendFrameEnd();
            lastSentTimestamp = ts;
        } catch (IOException e) {
            closeClient();
        }
    }

    /** Sends every tile regardless of change state (full frame). */
    private void sendFullFrame() {
        byte[][] buffers = memory.getTileBuffers().get();
        if (buffers == null) {
            return;
        }
        int cols = memory.getTileCols().get();
        int rows = memory.getTileRows().get();
        int outW = memory.getOutputWidth().get();
        int outH = memory.getOutputHeight().get();
        int tileSize = memory.getTileSize().get();
        int[] types = memory.getTileTypes().get();
        try {
            for (int r = 0; r < rows; r++) {
                int y = r * tileSize;
                int h = Math.min(tileSize, outH - y);
                for (int c = 0; c < cols; c++) {
                    int x = c * tileSize;
                    int w = Math.min(tileSize, outW - x);
                    int idx = r * cols + c;
                    int type = (types != null && types.length > idx) ? types[idx] : Protocol.TYPE_JPG;
                    sender.sendSubImage(x, y, w, h, type, buffers[idx]);
                }
            }
            sender.sendFrameEnd();
        } catch (IOException e) {
            closeClient();
        }
    }

    private void closeClient() {
        try {
            if (clientSocket != null) {
                clientSocket.close();
            }
        } catch (IOException ignored) {
            // Ignore close errors.
        }
        clientSocket = null;
        receiver = null;
        sender = null;
        autoSend = false;
        System.out.println("Client disconnected.");
    }
}
