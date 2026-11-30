package pl.perigee.voir.protocol;

/**
 * Viewer-to-host commands.
 */
public interface Command {

    /** Request a single pack of information: {@code DUMP}. */
    record Dump() implements Command {}

    /** Start automatic streaming: {@code AUTO}. */
    record Auto() implements Command {}

    /** Stop automatic streaming: {@code STOP}. */
    record Stop() implements Command {}

    /** No-op / heartbeat: {@code NOOP}. */
    record Noop() implements Command {}

    /** Request a diagnostics report from the host: {@code DEBUG}. */
    record Debug() implements Command {}

    /** Move the mouse: {@code MOVE{X}:{Y}}. */
    record Move(int x, int y) implements Command {}

    /** Mouse button press/release: {@code LEFT}/{@code RGHT}:{@code DOWN}/{@code UP}. */
    record MouseButton(Button button, boolean down) implements Command {}

    /** Mouse wheel scroll: {@code SCRL{amount}} (positive = up). */
    record Scroll(int amount) implements Command {}

    /** Request a tile size change: {@code SETTILE{size}}. */
    record SetTileSize(int size) implements Command {}

    /** Request a codec change: {@code SETCODEC{JPG|PNG|MIXED_SIZE|MIXED_TIME}}. */
    record SetCodec(Codec codec) implements Command {}

    /** Request a worker-thread count change: {@code SETTHREADS{n}}. */
    record SetThreads(int n) implements Command {}

    /** Request a JPEG compression quality change: {@code SETQUALITY{n}} (1-100). */
    record SetQuality(int quality) implements Command {}

    /** Request a harvest (screen capture) interval change: {@code SETHARVEST{ms}}. */
    record SetHarvestInterval(int ms) implements Command {}

    /** Request a compression interval change: {@code SETCOMPRESS{ms}}. */
    record SetCompressInterval(int ms) implements Command {}

    /** Request a cursor tracking interval change: {@code SETCURSOR{ms}}. */
    record SetCursorInterval(int ms) implements Command {}

    /** Request a sender connection (send) interval change: {@code SETSEND{ms}}. */
    record SetSendInterval(int ms) implements Command {}

    /** Request a super-key mapping change: {@code SETSUPERKEY{WIN|MAC|AUTO}}. */
    record SetSuperKey(SuperKeyType type) implements Command {}

    /** Keyboard event: {@code VKEY}:{@code DOWN}/{@code UP}/{@code PRSS}:{VK}. */
    record Key(KeyAction action, int vk) implements Command {}

    enum Button { LEFT, RIGHT }

    enum KeyAction { DOWN, UP, PRESS }

    /**
     * Codec modes. The two {@code MIXED_*} modes both encode a tile twice and
     * then differ in what they optimise: size on the wire vs. time to first
     * result.
     */
    enum Codec { JPG, PNG, MIXED_SIZE, MIXED_TIME }
}
