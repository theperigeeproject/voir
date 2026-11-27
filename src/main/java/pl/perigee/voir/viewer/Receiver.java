package pl.perigee.voir.viewer;

import pl.perigee.voir.protocol.FrameBuffer;
import pl.perigee.voir.protocol.Message;
import pl.perigee.voir.protocol.Protocol;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Receives sender-to-viewer messages ({@code CUR}, {@code RES}, {@code DSP},
 * {@code SCR}) and dispatches parsed {@link Message}s.
 */
public final class Receiver {

    private final FrameBuffer buffer = new FrameBuffer();

    /** Receives each parsed message. Dummy by default. */
    private Consumer<Message> messageDispatcher = m -> {};

    public Receiver() {
        buffer.setFrameDispatcher(this::onFrame);
    }

    public void setMessageDispatcher(Consumer<Message> messageDispatcher) {
        this.messageDispatcher = messageDispatcher;
    }

    /** Appends incoming bytes and dispatches any complete messages. */
    public void accept(byte[] incoming) {
        buffer.accept(incoming);
    }

    private void onFrame(byte[] payload) {
        Message msg = parse(payload);
        if (msg != null) {
            messageDispatcher.accept(msg);
        }
    }

    private static Message parse(byte[] payload) {
        if (payload.length < 3) {
            return null;
        }
        // TILE and PONG are 4-character prefixes; check them before the 3-char switch.
        if (payload.length >= 4 && startsWith(payload, Protocol.TILE)) {
            return parseTileSize(payload);
        }
        if (payload.length >= 4 && startsWith(payload, Protocol.PONG)) {
            return new Message.Pong();
        }
        String prefix = new String(payload, 0, 3, StandardCharsets.US_ASCII);
        switch (prefix) {
            case Protocol.CUR: {
                int[] xy = parseXY(payload, 3);
                return xy == null ? null : new Message.Cursor(xy[0], xy[1]);
            }
            case Protocol.RES: {
                int[] xy = parseXY(payload, 3);
                return xy == null ? null : new Message.Resolution(xy[0], xy[1]);
            }
            case Protocol.DSP: {
                int[] xy = parseXY(payload, 3);
                return xy == null ? null : new Message.Desktop(xy[0], xy[1]);
            }
            case Protocol.SCR:
                return parseSubImage(payload);
            case Protocol.FRM:
                return new Message.FrameEnd();
            case Protocol.DBG:
                return new Message.Debug(new String(payload, Protocol.DBG.length(),
                        payload.length - Protocol.DBG.length(), StandardCharsets.US_ASCII));
            default:
                return null;
        }
    }

    private static boolean startsWith(byte[] payload, String s) {
        for (int i = 0; i < s.length(); i++) {
            if (payload[i] != (byte) s.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int[] parseXY(byte[] payload, int off) {
        int colon = -1;
        for (int i = off; i < payload.length; i++) {
            if (payload[i] == ':') {
                colon = i;
                break;
            }
        }
        if (colon == -1) {
            return null;
        }
        String xs = new String(payload, off, colon - off, StandardCharsets.US_ASCII);
        String ys = new String(payload, colon + 1, payload.length - colon - 1, StandardCharsets.US_ASCII);
        try {
            return new int[]{Integer.parseInt(xs), Integer.parseInt(ys)};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Message.TileSize parseTileSize(byte[] payload) {
        String s = new String(payload, Protocol.TILE.length(), payload.length - Protocol.TILE.length(),
                StandardCharsets.US_ASCII);
        try {
            return new Message.TileSize(Integer.parseInt(s));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Message.SubImage parseSubImage(byte[] payload) {
        int colonCount = 0;
        int colonIdx = -1;
        for (int i = 0; i < payload.length; i++) {
            if (payload[i] == ':') {
                colonCount++;
                if (colonCount == 5) {
                    colonIdx = i;
                    break;
                }
            }
        }
        if (colonIdx == -1) {
            return null;
        }
        String header = new String(payload, 3, colonIdx - 3, StandardCharsets.US_ASCII);
        String[] parts = header.split(":");
        if (parts.length != 5) {
            return null;
        }
        try {
            int x = Integer.parseInt(parts[0]);
            int y = Integer.parseInt(parts[1]);
            int w = Integer.parseInt(parts[2]);
            int h = Integer.parseInt(parts[3]);
            int t = Integer.parseInt(parts[4]);
            byte[] data = Arrays.copyOfRange(payload, colonIdx + 1, payload.length);
            return new Message.SubImage(x, y, w, h, t, data);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
