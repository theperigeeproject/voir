package dev.remotedesktop.client;

import dev.remotedesktop.LoopRunner;
import dev.remotedesktop.protocol.Message;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client-side loop runner maintaining a connection to the server.
 *
 * <p>Connects to a configurable host/port (default localhost:5069). If the
 * connection fails or drops, it retries after a configurable delay. Reads
 * incoming server messages and can send commands.</p>
 */
public final class ClientConnection extends LoopRunner {

    public static final String DEFAULT_HOST = "localhost";
    public static final int DEFAULT_PORT = 5069;
    public static final int DEFAULT_RECONNECT_MS = 2000;

    private volatile String host;
    private volatile int port;
    private final int reconnectMs;

    /** Gate: the loop runs dry until {@link #connect(String, int)} is called. */
    private final AtomicBoolean launched = new AtomicBoolean(false);

    private Socket socket;
    private ClientSender sender;
    private ClientReceiver receiver;

    /** Server's native screen resolution (from {@code RES}). */
    private int nativeWidth = 0;
    private int nativeHeight = 0;

    /** Displayed desktop image resolution (from {@code DSP}). */
    private int displayWidth = 0;
    private int displayHeight = 0;

    public ClientConnection() {
        this(DEFAULT_HOST, DEFAULT_PORT);
    }

    public ClientConnection(String host, int port) {
        this(host, port, DEFAULT_RECONNECT_MS);
    }

    public ClientConnection(String host, int port, int reconnectMs) {
        super(50);
        this.host = host;
        this.port = port;
        this.reconnectMs = reconnectMs;
    }

    @Override
    protected boolean shouldSkip() {
        return !launched.get();
    }

    @Override
    protected void tick() {
        if (socket == null || socket.isClosed()) {
            connect();
            return;
        }

        readIncoming();
    }

    /**
     * Sets the target host/port and starts the connection loop. Drops any
     * existing connection first.
     */
    public void connect(String host, int port) {
        this.host = host;
        this.port = port;
        closeConnection();
        launched.set(true);
    }

    private void connect() {
        try {
            socket = new Socket(host, port);
            sender = new ClientSender(socket.getOutputStream());
            receiver = new ClientReceiver();
            receiver.setMessageDispatcher(this::onMessage);
            System.out.println("Connected to " + host + ":" + port);
        } catch (IOException e) {
            System.out.println("Connection to " + host + ":" + port
                    + " failed; retrying in " + reconnectMs + "ms");
            sleep(reconnectMs);
        }
    }

    private void readIncoming() {
        try {
            InputStream in = socket.getInputStream();
            int available = in.available();
            if (available <= 0) {
                return;
            }
            byte[] buf = new byte[available];
            int read = in.read(buf);
            if (read == -1) {
                closeConnection();
                return;
            }
            receiver.accept(buf);
        } catch (IOException e) {
            closeConnection();
        }
    }

    private void onMessage(Message message) {
        ClientMemory memory = ClientMemory.getInstance();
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
        } else if (message instanceof Message.FrameEnd) {
            memory.getFrameVersion().incrementAndGet();
        } else if (message instanceof Message.TileSize t) {
            memory.getTileSize().set(t.size());
        } else if (message instanceof Message.Cursor c) {
            memory.getCursorX().set(c.x());
            memory.getCursorY().set(c.y());
        }
    }

    /** Sends a {@code DUMP} command (request a single pack of information). */
    public void sendDump() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendDump();
        } catch (IOException e) {
            closeConnection();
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
            closeConnection();
        }
    }

    /**
     * Sends a {@code MOVE} command. The given coordinates are in the client's
     * display space and are scaled to the server's native resolution.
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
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
            closeConnection();
        }
    }

    /** Sends a {@code SETCODEC{codec}} command (request codec change). */
    public void sendSetCodec(dev.remotedesktop.protocol.Command.Codec codec) {
        if (sender == null) {
            return;
        }
        try {
            sender.sendSetCodec(codec);
        } catch (IOException e) {
            closeConnection();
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
        return socket != null && !socket.isClosed();
    }

    /** Sends a {@code NOOP} command (no-op / heartbeat). */
    public void sendNoop() {
        if (sender == null) {
            return;
        }
        try {
            sender.sendNoop();
        } catch (IOException e) {
            closeConnection();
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
            closeConnection();
        }
    }

    private void closeConnection() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
            // Ignore close errors.
        }
        socket = null;
        sender = null;
        receiver = null;
        System.out.println("Disconnected from server.");
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
