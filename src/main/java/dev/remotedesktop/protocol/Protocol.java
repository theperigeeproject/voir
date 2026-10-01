package dev.remotedesktop.protocol;

/**
 * Wire protocol constants shared by client and server.
 */
public final class Protocol {

    private Protocol() {
    }

    // Client -> Server commands
    public static final String DUMP = "DUMP";
    public static final String AUTO = "AUTO";
    public static final String STOP = "STOP";
    public static final String NOOP = "NOOP";

    public static final String MOVE = "MOVE";
    public static final String LEFT = "LEFT";
    public static final String RGHT = "RGHT";
    public static final String VKEY = "VKEY";

    public static final String DOWN = "DOWN";
    public static final String UP = "UP";
    public static final String PRSS = "PRSS";

    // Server -> Client messages
    public static final String CUR = "CUR";
    public static final String RES = "RES";
    public static final String DSP = "DSP";
    public static final String SCR = "SCR";

    // Sub-image data types
    public static final int TYPE_JPG = 0;

    /**
     * Marker sent in the {@code SCR} DATA field when the frame is unchanged
     * from the previous one ("same buffer"): only the timestamp advances,
     * the image stays the same.
     */
    public static final byte[] SAME_BUFFER = new byte[]{(byte) 0xC0, (byte) 0xFF, (byte) 0xEE};
}
