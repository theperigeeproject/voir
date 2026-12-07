package pl.perigee.voir.protocol;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Buffers incoming bytes and extracts complete frames, dispatching their
 * payloads to a {@link Consumer}.
 *
 * <p>Handles arbitrary packet splits: flags may straddle append boundaries,
 * so the unfinished rest of the buffer is rescanned after each append.</p>
 */
public final class FrameBuffer {

    /** Default maximum accepted frame size (payload + flags), in bytes. */
    public static final int DEFAULT_MAX_FRAME_SIZE = 1_048_576; // 1 MiB

    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    private final int maxFrameSize;

    /** Receives each extracted frame payload. Dummy by default. */
    private Consumer<byte[]> frameDispatcher = b -> {};

    public FrameBuffer() {
        this(DEFAULT_MAX_FRAME_SIZE);
    }

    public FrameBuffer(int maxFrameSize) {
        this.maxFrameSize = maxFrameSize;
    }

    public void setFrameDispatcher(Consumer<byte[]> frameDispatcher) {
        this.frameDispatcher = frameDispatcher;
    }

    /** Appends incoming bytes and processes any complete frames. */
    public void accept(byte[] incoming) {
        buffer.write(incoming, 0, incoming.length);
        process();
    }

    /**
     * Dispatches every complete frame in the buffer and keeps the unfinished rest.
     *
     * <p>The size cap applies to each frame on its own: one read may well hold
     * many frames that exceed it together.</p>
     */
    private void process() {
        byte[] data = buffer.toByteArray();
        int pos = 0; // everything before it is dispatched or discarded
        try {
            while (true) {
                int start = indexOf(data, FrameEncoder.START_FLAG, pos, data.length);
                if (start == -1) {
                    pos = Math.max(pos, possibleFlagStart(data));
                    return;
                }
                pos = start; // Discard garbage preceding the start flag.

                int payload = start + FrameEncoder.START_FLAG.length;
                int nextStart = indexOf(data, FrameEncoder.START_FLAG, payload, data.length);
                // Look no further than the next start flag, so that no part of the
                // data is searched again for every frame.
                int end = indexOf(data, FrameEncoder.END_FLAG, payload,
                        nextStart == -1 ? data.length : nextStart);
                if (nextStart != -1 && end == -1) {
                    // A newer start flag precedes any end flag: discard up to it.
                    pos = nextStart;
                    continue;
                }
                if (end == -1) {
                    // No end flag yet; wait for more data, but not without bound.
                    if (data.length - start > maxFrameSize) {
                        pos = possibleFlagStart(data);
                    }
                    return;
                }

                pos = end + FrameEncoder.END_FLAG.length;
                if (pos - start <= maxFrameSize) {
                    frameDispatcher.accept(Arrays.copyOfRange(data, payload, end));
                }
            }
        } finally {
            buffer.reset();
            buffer.write(data, pos, data.length - pos);
        }
    }

    /** Where a start flag cut off at the end of the data could begin at the earliest. */
    private static int possibleFlagStart(byte[] data) {
        return Math.max(0, data.length - (FrameEncoder.START_FLAG.length - 1));
    }

    /** First index of {@code needle} that lies entirely within {@code [from, to)}, or -1. */
    private static int indexOf(byte[] haystack, byte[] needle, int from, int to) {
        outer:
        for (int i = from; i <= to - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
