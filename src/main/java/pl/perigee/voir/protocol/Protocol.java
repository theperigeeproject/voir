package pl.perigee.voir.protocol;

/**
 * Wire protocol constants shared by host and viewer.
 */
public final class Protocol {

    private Protocol() {
    }

    // Viewer -> Host commands
    public static final String DUMP = "DUMP";
    public static final String AUTO = "AUTO";
    public static final String STOP = "STOP";
    public static final String NOOP = "NOOP";

    public static final String MOVE = "MOVE";
    public static final String LEFT = "LEFT";
    public static final String RGHT = "RGHT";
    public static final String VKEY = "VKEY";
    public static final String SCRL = "SCRL";
    public static final String SETTILE = "SETTILE";
    public static final String SETCODEC = "SETCODEC";
    public static final String SETTHREADS = "SETTHREADS";
    public static final String SETQUALITY = "SETQUALITY";
    public static final String SETHARVEST = "SETHARVEST";
    public static final String SETCOMPRESS = "SETCOMPRESS";
    public static final String SETCURSOR = "SETCURSOR";
    public static final String SETSEND = "SETSEND";
    public static final String SETSUPERKEY = "SETSUPERKEY";
    public static final String DEBUG = "DEBUG";

    public static final String DOWN = "DOWN";
    public static final String UP = "UP";
    public static final String PRSS = "PRSS";

    // Host -> Viewer messages
    public static final String CUR = "CUR";
    public static final String RES = "RES";
    public static final String DSP = "DSP";
    public static final String SCR = "SCR";
    public static final String FRM = "FRM";
    public static final String TILE = "TILE";
    public static final String DBG = "DBG";
    public static final String PONG = "PONG";

    // Sub-image data types
    public static final int TYPE_JPG = 0;
    public static final int TYPE_PNG = 1;

    // Codec selection modes (SETCODEC payload). A mode is not a wire type:
    // each MIXED_* mode encodes a tile as JPG or PNG and sends it with that
    // concrete TYPE_JPG / TYPE_PNG.
    //
    // MIXED_SIZE (2): encode both, send the smaller one. Optimises bytes on the
    // wire — transfer, not fidelity. A slightly larger PNG can lose to a lossy
    // JPEG here; that is the deal this mode makes.
    public static final int TYPE_MIXED_SIZE = 2;

    // MIXED_TIME (3): encode both in parallel, send whichever finishes first and
    // abandon the other. Optimises tile latency, not size (JPEG nearly always
    // wins the race).
    public static final int TYPE_MIXED_TIME = 3;

    // Codec names (SETCODEC payload). There is deliberately no bare "MIXED" on
    // the wire: the two mixed modes are the only options, so nothing parses two
    // ways. Renamed before release, which is why no compatibility alias exists.
    public static final String JPG = "JPG";
    public static final String PNG = "PNG";
    public static final String MIXED_SIZE = "MIXED_SIZE";
    public static final String MIXED_TIME = "MIXED_TIME";

    // Default sender loop intervals in milliseconds, aiming at about 30 fps.
    // The viewer needs them too: it shows the settings but cannot query them.
    // Compression and sending only act on a new frame, so short intervals there
    // cut latency at little cost; the harvest interval sets the pace.
    public static final int DEFAULT_HARVEST_INTERVAL_MS = 20;
    public static final int DEFAULT_COMPRESSION_INTERVAL_MS = 10;
    public static final int DEFAULT_CURSOR_INTERVAL_MS = 20;
    public static final int DEFAULT_SEND_INTERVAL_MS = 10;
}
