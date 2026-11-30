package pl.perigee.voir.viewer;

import pl.perigee.voir.protocol.FrameEncoder;
import pl.perigee.voir.protocol.Protocol;
import pl.perigee.voir.protocol.SuperKeyType;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Sends viewer-to-sender commands over an output stream.
 */
public final class Transmitter {

    private final FrameEncoder encoder = new FrameEncoder();
    private final OutputStream out;

    public Transmitter(OutputStream out) {
        this.out = out;
    }

    /** Sends {@code DUMP} — request a single pack of information. */
    public void sendDump() throws IOException {
        send(Protocol.DUMP);
    }

    /** Sends {@code AUTO} — start automatic data streaming. */
    public void sendAuto() throws IOException {
        send(Protocol.AUTO);
    }

    /** Sends {@code STOP} — stop automatic data streaming. */
    public void sendStop() throws IOException {
        send(Protocol.STOP);
    }

    /** Sends {@code NOOP} — no-op / heartbeat. */
    public void sendNoop() throws IOException {
        send(Protocol.NOOP);
    }

    /** Sends {@code DEBUG} — request a diagnostics report from the sender. */
    public void sendDebug() throws IOException {
        send(Protocol.DEBUG);
    }

    /** Sends {@code MOVE{X}:{Y}} — move the mouse to (x, y). */
    public void sendMove(int x, int y) throws IOException {
        send(Protocol.MOVE + x + ":" + y);
    }

    /** Sends {@code LEFT:DOWN} — press the left mouse button. */
    public void sendLeftDown() throws IOException {
        send(Protocol.LEFT + ":" + Protocol.DOWN);
    }

    /** Sends {@code LEFT:UP} — release the left mouse button. */
    public void sendLeftUp() throws IOException {
        send(Protocol.LEFT + ":" + Protocol.UP);
    }

    /** Sends {@code RGHT:DOWN} — press the right mouse button. */
    public void sendRightDown() throws IOException {
        send(Protocol.RGHT + ":" + Protocol.DOWN);
    }

    /** Sends {@code RGHT:UP} — release the right mouse button. */
    public void sendRightUp() throws IOException {
        send(Protocol.RGHT + ":" + Protocol.UP);
    }

    /** Sends {@code VKEY:DOWN:{VK}} — key down for the given virtual key code. */
    public void sendKeyDown(int vk) throws IOException {
        send(Protocol.VKEY + ":" + Protocol.DOWN + ":" + vk);
    }

    /** Sends {@code VKEY:UP:{VK}} — key up for the given virtual key code. */
    public void sendKeyUp(int vk) throws IOException {
        send(Protocol.VKEY + ":" + Protocol.UP + ":" + vk);
    }

    /** Sends {@code VKEY:PRSS:{VK}} — key press for the given virtual key code. */
    public void sendKeyPress(int vk) throws IOException {
        send(Protocol.VKEY + ":" + Protocol.PRSS + ":" + vk);
    }

    /** Sends {@code SCRL{amount}} — mouse wheel scroll (positive = up). */
    public void sendScroll(int amount) throws IOException {
        send(Protocol.SCRL + amount);
    }

    /** Sends {@code SETTILE{size}} — request a tile size change. */
    public void sendSetTileSize(int size) throws IOException {
        send(Protocol.SETTILE + size);
    }

    /** Sends {@code SETCODEC{JPG|PNG|MIXED_SIZE|MIXED_TIME}} — request a codec change. */
    public void sendSetCodec(pl.perigee.voir.protocol.Command.Codec codec) throws IOException {
        String name = switch (codec) {
            case JPG -> Protocol.JPG;
            case PNG -> Protocol.PNG;
            case MIXED_SIZE -> Protocol.MIXED_SIZE;
            case MIXED_TIME -> Protocol.MIXED_TIME;
        };
        send(Protocol.SETCODEC + name);
    }

    /** Sends {@code SETTHREADS{n}} — request a worker-thread count change. */
    public void sendSetThreads(int n) throws IOException {
        send(Protocol.SETTHREADS + n);
    }

    /** Sends {@code SETQUALITY{n}} — request a JPEG quality change. */
    public void sendSetQuality(int quality) throws IOException {
        send(Protocol.SETQUALITY + quality);
    }

    /** Sends {@code SETHARVEST{ms}} — request a harvest interval change. */
    public void sendSetHarvestInterval(int ms) throws IOException {
        send(Protocol.SETHARVEST + ms);
    }

    /** Sends {@code SETCOMPRESS{ms}} — request a compression interval change. */
    public void sendSetCompressInterval(int ms) throws IOException {
        send(Protocol.SETCOMPRESS + ms);
    }

    /** Sends {@code SETCURSOR{ms}} — request a cursor tracking interval change. */
    public void sendSetCursorInterval(int ms) throws IOException {
        send(Protocol.SETCURSOR + ms);
    }

    /** Sends {@code SETSEND{ms}} — request a sender connection (send) interval change. */
    public void sendSetSendInterval(int ms) throws IOException {
        send(Protocol.SETSEND + ms);
    }

    /** Sends {@code SETSUPERKEY{WIN|MAC|AUTO}} — request a super-key mapping change. */
    public void sendSetSuperKey(SuperKeyType type) throws IOException {
        send(Protocol.SETSUPERKEY + type.name());
    }

    private void send(String command) throws IOException {
        out.write(encoder.encode(command.getBytes(StandardCharsets.US_ASCII)));
        out.flush();
    }
}
