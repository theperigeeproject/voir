package dev.remotedesktop.protocol;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Buffers incoming bytes and extracts complete frames, dispatching their
 * payloads to a {@link Consumer}.
 *
 * <p>Handles arbitrary packet splits: flags may straddle append boundaries,
 * so the whole buffer is (re)scanned after each append and extraction.</p>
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

    private void process() {
        while (true) {
            byte[] data = buffer.toByteArray();

            // Guard against unbounded growth / corrupt frames.
            if (data.length > maxFrameSize) {
                int startIdx = indexOf(data, FrameEncoder.START_FLAG, 0);
                if (startIdx > 0) {
                    discardFromFront(data, startIdx);
                    continue;
                }
                // No usable start flag within the limit: drop everything.
                buffer.reset();
                return;
            }

            int startIdx = indexOf(data, FrameEncoder.START_FLAG, 0);
            if (startIdx == -1) {
                // No start flag. Keep only a possible trailing partial flag
                // (which may complete on the next append).
                int keep = Math.min(data.length, FrameEncoder.START_FLAG.length - 1);
                if (keep < data.length) {
                    buffer.reset();
                    buffer.write(data, data.length - keep, keep);
                }
                return;
            }

            if (startIdx > 0) {
                // Discard garbage preceding the start flag.
                discardFromFront(data, startIdx);
                continue;
            }

            int endIdx = indexOf(data, FrameEncoder.END_FLAG, FrameEncoder.START_FLAG.length);
            int nextStartIdx = indexOf(data, FrameEncoder.START_FLAG, FrameEncoder.START_FLAG.length);

            if (nextStartIdx != -1 && (endIdx == -1 || nextStartIdx < endIdx)) {
                // A newer start flag precedes any end flag: discard up to it.
                discardFromFront(data, nextStartIdx);
                continue;
            }

            if (endIdx == -1) {
                // No end flag yet; wait for more data.
                return;
            }

            byte[] payload = Arrays.copyOfRange(data, FrameEncoder.START_FLAG.length, endIdx);
            discardFromFront(data, endIdx + FrameEncoder.END_FLAG.length);
            frameDispatcher.accept(payload);
        }
    }

    private void discardFromFront(byte[] data, int n) {
        buffer.reset();
        buffer.write(data, n, data.length - n);
    }

    private static int indexOf(byte[] haystack, byte[] needle, int fromIndex) {
        outer:
        for (int i = fromIndex; i <= haystack.length - needle.length; i++) {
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
