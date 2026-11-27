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

    // Codec selection modes (SETCODEC payload). MIXED is a mode, not a wire
    // type: each tile is encoded as JPG or PNG and sent with that concrete type.
    public static final int TYPE_MIXED = 2;

    // Codec names (SETCODEC payload)
    public static final String JPG = "JPG";
    public static final String PNG = "PNG";
    public static final String MIXED = "MIXED";
}
