package dev.remotedesktop.server;

import java.nio.charset.StandardCharsets;

/**
 * Interprets frame payloads: builds server→client messages and parses
 * client→server commands.
 */
public final class FrameInterpreter {

    /** Image data type: JPEG. */
    public static final int TYPE_JPG = 0;

    /** Client → server commands. */
    public enum Command {
        DUMP, AUTO, STOP, UNKNOWN;

        public static Command parse(byte[] payload) {
            String s = new String(payload, StandardCharsets.US_ASCII);
            switch (s) {
                case "DUMP":
                    return DUMP;
                case "AUTO":
                    return AUTO;
                case "STOP":
                    return STOP;
                default:
                    return UNKNOWN;
            }
        }
    }

    private FrameInterpreter() {
    }

    /** "CUR{X}:{Y}" — cursor position. */
    public static byte[] cursor(int x, int y) {
        return ascii("CUR" + x + ":" + y);
    }

    /** "RES{X}:{Y}" — initial screen resolution. */
    public static byte[] resolution(int x, int y) {
        return ascii("RES" + x + ":" + y);
    }

    /** "DSP{X}:{Y}" — provided desktop image resolution. */
    public static byte[] desktopSize(int x, int y) {
        return ascii("DSP" + x + ":" + y);
    }

    /** "SCR{X}:{Y}:{W}:{H}:{T}:{DATA}" — desktop (sub)image. */
    public static byte[] screen(int x, int y, int w, int h, int type, byte[] data) {
        byte[] header = ascii("SCR" + x + ":" + y + ":" + w + ":" + h + ":" + type + ":");
        byte[] out = new byte[header.length + data.length];
        System.arraycopy(header, 0, out, 0, header.length);
        System.arraycopy(data, 0, out, header.length, data.length);
        return out;
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }
}
