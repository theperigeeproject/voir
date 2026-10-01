package dev.remotedesktop.protocol;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Wraps a payload into a frame delimited by start/end flags.
 *
 * <p>Start flag: ASCII "CAFEBABE" (8 bytes) + int32 0xCAFEBABE (4 bytes).
 * End flag: ASCII "DEADBEEF" (8 bytes) + int32 0xDEADBEEF (4 bytes).</p>
 */
public final class FrameEncoder {

    public static final byte[] START_FLAG = buildFlag("CAFEBABE", 0xCAFEBABE);
    public static final byte[] END_FLAG = buildFlag("DEADBEEF", 0xDEADBEEF);

    /** Wraps {@code payload} with start and end flags. */
    public byte[] encode(byte[] payload) {
        ByteArrayOutputStream baos =
                new ByteArrayOutputStream(START_FLAG.length + payload.length + END_FLAG.length);
        DataOutputStream dos = new DataOutputStream(baos);
        try {
            dos.write(START_FLAG);
            dos.write(payload);
            dos.write(END_FLAG);
        } catch (IOException e) {
            throw new RuntimeException("Frame encoding failed", e);
        }
        return baos.toByteArray();
    }

    private static byte[] buildFlag(String ascii, int magic) {
        byte[] asciiBytes = ascii.getBytes(StandardCharsets.US_ASCII);
        byte[] flag = new byte[asciiBytes.length + 4];
        System.arraycopy(asciiBytes, 0, flag, 0, asciiBytes.length);
        int off = asciiBytes.length;
        flag[off] = (byte) (magic >>> 24);
        flag[off + 1] = (byte) (magic >>> 16);
        flag[off + 2] = (byte) (magic >>> 8);
        flag[off + 3] = (byte) magic;
        return flag;
    }
}
