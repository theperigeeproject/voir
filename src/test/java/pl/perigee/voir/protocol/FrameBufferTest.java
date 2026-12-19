package pl.perigee.voir.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class FrameBufferTest {

    @Test
    void extractsSingleFrame() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        byte[] payload = "hello".getBytes(StandardCharsets.US_ASCII);
        buffer.accept(encoder.encode(payload));

        assertEquals(1, frames.size());
        assertArrayEquals(payload, frames.get(0));
    }

    @Test
    void extractsMultipleFramesInOneChunk() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        byte[] a = encoder.encode("one".getBytes(StandardCharsets.US_ASCII));
        byte[] b = encoder.encode("two".getBytes(StandardCharsets.US_ASCII));
        byte[] c = encoder.encode("three".getBytes(StandardCharsets.US_ASCII));

        byte[] combined = new byte[a.length + b.length + c.length];
        System.arraycopy(a, 0, combined, 0, a.length);
        System.arraycopy(b, 0, combined, a.length, b.length);
        System.arraycopy(c, 0, combined, a.length + b.length, c.length);

        buffer.accept(combined);

        assertEquals(3, frames.size());
        assertArrayEquals("one".getBytes(StandardCharsets.US_ASCII), frames.get(0));
        assertArrayEquals("two".getBytes(StandardCharsets.US_ASCII), frames.get(1));
        assertArrayEquals("three".getBytes(StandardCharsets.US_ASCII), frames.get(2));
    }

    @Test
    void handlesArbitraryByteSplit() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        byte[] payload = "payload-data".getBytes(StandardCharsets.US_ASCII);
        byte[] full = encoder.encode(payload);

        // Feed one byte at a time.
        for (byte b : full) {
            buffer.accept(new byte[]{b});
        }

        assertEquals(1, frames.size());
        assertArrayEquals(payload, frames.get(0));
    }

    @Test
    void handlesSplitAcrossFlagBoundary() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        byte[] payload = "abcdefghij".getBytes(StandardCharsets.US_ASCII);
        byte[] full = encoder.encode(payload);

        // Split in the middle of the start flag.
        int split = FrameEncoder.START_FLAG.length / 2;
        byte[] part1 = new byte[split];
        byte[] part2 = new byte[full.length - split];
        System.arraycopy(full, 0, part1, 0, split);
        System.arraycopy(full, split, part2, 0, part2.length);

        buffer.accept(part1);
        assertEquals(0, frames.size());
        buffer.accept(part2);

        assertEquals(1, frames.size());
        assertArrayEquals(payload, frames.get(0));
    }

    @Test
    void discardsGarbageBeforeStartFlag() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        byte[] payload = "data".getBytes(StandardCharsets.US_ASCII);
        byte[] full = encoder.encode(payload);

        byte[] garbage = "garbage-garbage".getBytes(StandardCharsets.US_ASCII);
        byte[] combined = new byte[garbage.length + full.length];
        System.arraycopy(garbage, 0, combined, 0, garbage.length);
        System.arraycopy(full, 0, combined, garbage.length, full.length);

        buffer.accept(combined);

        assertEquals(1, frames.size());
        assertArrayEquals(payload, frames.get(0));
    }

    @Test
    void discardsDataBeforeNewerStartFlag() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        // First frame: start flag, then "junk", then a second start flag,
        // then real payload and end flag.
        byte[] payload = "real".getBytes(StandardCharsets.US_ASCII);
        byte[] junk = "junk".getBytes(StandardCharsets.US_ASCII);
        byte[] combined = new byte[FrameEncoder.START_FLAG.length + junk.length
                + FrameEncoder.START_FLAG.length + payload.length + FrameEncoder.END_FLAG.length];
        System.arraycopy(FrameEncoder.START_FLAG, 0, combined, 0, FrameEncoder.START_FLAG.length);
        System.arraycopy(junk, 0, combined, FrameEncoder.START_FLAG.length, junk.length);
        System.arraycopy(FrameEncoder.START_FLAG, 0, combined,
                FrameEncoder.START_FLAG.length + junk.length, FrameEncoder.START_FLAG.length);
        System.arraycopy(payload, 0, combined,
                FrameEncoder.START_FLAG.length + junk.length + FrameEncoder.START_FLAG.length, payload.length);
        System.arraycopy(FrameEncoder.END_FLAG, 0, combined,
                combined.length - FrameEncoder.END_FLAG.length, FrameEncoder.END_FLAG.length);

        buffer.accept(combined);

        assertEquals(1, frames.size());
        assertArrayEquals(payload, frames.get(0));
    }

    @Test
    void emptyPayloadProducesEmptyFrame() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        buffer.accept(encoder.encode(new byte[0]));

        assertEquals(1, frames.size());
        assertEquals(0, frames.get(0).length);
    }

    @Test
    void dropsOversizedBufferWithoutStartFlag() {
        FrameBuffer buffer = new FrameBuffer(16);
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        byte[] garbage = new byte[100];
        for (int i = 0; i < garbage.length; i++) {
            garbage[i] = (byte) i;
        }
        buffer.accept(garbage);
        // No frames, and no exception.
        assertTrue(frames.isEmpty());
    }

    @Test
    void deliversValidFramesWhenOneReadExceedsTheFrameCap() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer(); // 1 MiB cap
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        // 20 frames of 64 KiB: each far below the cap, 1.25 MiB together.
        ByteArrayOutputStream read = new ByteArrayOutputStream();
        for (int i = 0; i < 20; i++) {
            read.writeBytes(encoder.encode(new byte[64 * 1024]));
        }
        buffer.accept(read.toByteArray());

        assertEquals(20, frames.size());
    }

    @Test
    void dropsOnlyTheOversizedFrame() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer(100);
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        ByteArrayOutputStream read = new ByteArrayOutputStream();
        read.writeBytes(encoder.encode(new byte[]{1}));
        read.writeBytes(encoder.encode(new byte[200]));
        read.writeBytes(encoder.encode(new byte[]{2}));
        buffer.accept(read.toByteArray());

        assertEquals(2, frames.size());
        assertArrayEquals(new byte[]{1}, frames.get(0));
        assertArrayEquals(new byte[]{2}, frames.get(1));
    }

    @Test
    void recoversAfterAnUnfinishedFrameOutgrowsTheCap() {
        FrameEncoder encoder = new FrameEncoder();
        FrameBuffer buffer = new FrameBuffer(100);
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        buffer.accept(FrameEncoder.START_FLAG);
        for (int i = 0; i < 10; i++) {
            buffer.accept(new byte[50]); // never finished
        }
        buffer.accept(encoder.encode(new byte[]{7}));

        assertEquals(1, frames.size());
        assertArrayEquals(new byte[]{7}, frames.get(0));
    }

    @Test
    void aFloodOfStartFlagsDoesNotStallTheBuffer() {
        FrameBuffer buffer = new FrameBuffer();
        List<byte[]> frames = new ArrayList<>();
        buffer.setFrameDispatcher(frames::add);

        // 2 MiB. Searching the rest of the data for every flag would take minutes.
        ByteArrayOutputStream read = new ByteArrayOutputStream();
        while (read.size() < 2 * 1024 * 1024) {
            read.writeBytes(FrameEncoder.START_FLAG);
        }
        read.writeBytes(new FrameEncoder().encode(new byte[]{5}));

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> buffer.accept(read.toByteArray()));
        assertEquals(1, frames.size());
        assertArrayEquals(new byte[]{5}, frames.get(0));
    }
}
