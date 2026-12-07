package pl.perigee.voir.sender;

import pl.perigee.voir.protocol.Protocol;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.io.IOException;

/**
 * Tracks the current mouse cursor position and pushes it to the viewer.
 *
 * <p>Runs on its own loop (interval configurable via {@code SETCURSOR}) so
 * cursor latency is independent of the frame loop. In AUTO mode, a changed
 * position is sent immediately, taking the shared transmit lock first so it
 * never interleaves with a frame send on the wire.</p>
 */
public final class CursorTracker extends SenderLoopRunner {

    /** Last cursor position sent (dedup), reset when disconnected. */
    private int lastSentCursorX = -1;
    private int lastSentCursorY = -1;

    public CursorTracker() {
        super("cursor-tracker", Protocol.DEFAULT_CURSOR_INTERVAL_MS);
    }

    @Override
    protected void tick() {
        sleepMs.set(memory.getCursorIntervalMs().get());

        PointerInfo info = MouseInfo.getPointerInfo();
        if (info == null) {
            return;
        }
        Point p = info.getLocation();
        memory.getMouseX().set(p.x);
        memory.getMouseY().set(p.y);

        Transmitter transmitter = memory.getTransmitter().get();
        if (transmitter == null) {
            // Disconnected: reset dedup so the next connection re-sends.
            lastSentCursorX = -1;
            lastSentCursorY = -1;
            return;
        }
        if (!memory.getAutoSend().get()) {
            return;
        }
        if (p.x == lastSentCursorX && p.y == lastSentCursorY) {
            return;
        }

        memory.acquireTransmitting();
        try {
            transmitter.sendCursor(p.x, p.y);
            lastSentCursorX = p.x;
            lastSentCursorY = p.y;
        } catch (IOException e) {
            // Transport broken; SenderConnection notices and closes it.
        } finally {
            memory.releaseTransmitting();
        }
    }
}
