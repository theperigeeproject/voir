package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.FrameEncoder;
import pl.perigee.voir.protocol.Protocol;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Sends sender-to-viewer messages over an output stream.
 */
public final class Transmitter {

    private final FrameEncoder encoder = new FrameEncoder();
    private final OutputStream out;

    public Transmitter(OutputStream out) {
        this.out = out;
    }

    /** Sends {@code CUR{X}:{Y}}. */
    public void sendCursor(int x, int y) throws IOException {
        send(Protocol.CUR + x + ":" + y);
    }

    /** Sends {@code RES{X}:{Y}}. */
    public void sendResolution(int x, int y) throws IOException {
        send(Protocol.RES + x + ":" + y);
    }

    /** Sends {@code DSP{X}:{Y}}. */
    public void sendDesktopResolution(int x, int y) throws IOException {
        send(Protocol.DSP + x + ":" + y);
    }

    /** Sends {@code FRM} — frame boundary marker. */
    public void sendFrameEnd() throws IOException {
        send(Protocol.FRM);
    }

    /** Sends {@code TILE{size}} — tile edge length in pixels. */
    public void sendTileSize(int size) throws IOException {
        send(Protocol.TILE + size);
    }

    /** Sends {@code PONG} — the reply to a viewer heartbeat. */
    public void sendPong() throws IOException {
        send(Protocol.PONG);
    }

    /** Sends {@code DBG{text}} — a multi-line diagnostics report. */
    public void sendDebug(String text) throws IOException {
        send(Protocol.DBG + text);
    }

    /** Sends {@code SCR{X}:{Y}:{W}:{H}:{T}:{DATA}}. */
    public void sendSubImage(int x, int y, int w, int h, int type, byte[] data) throws IOException {
        String header = Protocol.SCR + x + ":" + y + ":" + w + ":" + h + ":" + type + ":";
        byte[] headerBytes = header.getBytes(StandardCharsets.US_ASCII);
        byte[] payload = new byte[headerBytes.length + data.length];
        System.arraycopy(headerBytes, 0, payload, 0, headerBytes.length);
        System.arraycopy(data, 0, payload, headerBytes.length, data.length);
        out.write(encoder.encode(payload));
        out.flush();
    }

    private void send(String ascii) throws IOException {
        out.write(encoder.encode(ascii.getBytes(StandardCharsets.US_ASCII)));
        out.flush();
    }
}
