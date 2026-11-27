package pl.perigee.voir.protocol;

/**
 * Host-to-viewer messages.
 */
public interface Message {

    /** Cursor position: {@code CUR{X}:{Y}}. */
    record Cursor(int x, int y) implements Message {}

    /** Initial screen resolution: {@code RES{X}:{Y}}. */
    record Resolution(int x, int y) implements Message {}

    /** Provided desktop image resolution: {@code DSP{X}:{Y}}. */
    record Desktop(int x, int y) implements Message {}

    /** Desktop (sub)image: {@code SCR{X}:{Y}:{W}:{H}:{T}:{DATA}}. */
    record SubImage(int x, int y, int w, int h, int type, byte[] data) implements Message {}

    /** Frame boundary: {@code FRM} — marks the end of a frame's tiles. */
    record FrameEnd() implements Message {}

    /** Tile edge length in pixels: {@code TILE{size}}. */
    record TileSize(int size) implements Message {}

    /** Sender diagnostics report, multi-line text: {@code DBG{text}}. */
    record Debug(String text) implements Message {}

    /**
     * Reply to a {@code NOOP} heartbeat: {@code PONG}.
     *
     * <p>The host sends nothing while the screen is still, so the viewer's
     * liveness check needs a guaranteed periodic answer.</p>
     */
    record Pong() implements Message {}
}
