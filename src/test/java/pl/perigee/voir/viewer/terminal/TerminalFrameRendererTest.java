package pl.perigee.voir.viewer.terminal;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import pl.perigee.voir.TestSupport;
import pl.perigee.voir.viewer.ViewerMemory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The terminal renderer is a scheduling concern: repaint once per composed
 * frame, never twice for the same frame, and never go looking for a terminal in
 * the middle of a unit test.
 */
class TerminalFrameRendererTest {

    /** Records every paint and returns a recognisable marker. */
    private static final class FakePainter implements FramePainter {
        private final List<int[]> calls = new CopyOnWriteArrayList<>();

        @Override
        public byte[] paint(BufferedImage image, int cols, int rows) {
            calls.add(new int[]{cols, rows});
            return ("PAINTED " + cols + "x" + rows).getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public String name() {
            return "fake";
        }
    }

    /** Fails every paint, to prove the loop survives a bad terminal. */
    private static final class BrokenPainter implements FramePainter {
        @Override
        public byte[] paint(BufferedImage image, int cols, int rows) throws IOException {
            throw new IOException("chafa is not installed");
        }

        @Override
        public String name() {
            return "broken";
        }
    }

    private ViewerMemory memory;
    private ByteArrayOutputStream out;
    private TerminalSetup terminal;

    @BeforeEach
    void resetState() {
        memory = ViewerMemory.getInstance();
        memory.getFrameVersion().set(0);
        memory.getComposedImage().set(null);
        out = new ByteArrayOutputStream();
        terminal = new TerminalSetup(out);
    }

    @Test
    void paintsOncePerFrameVersion() throws Exception {
        memory.getComposedImage().set(image(64, 48));
        memory.getFrameVersion().set(1);

        FakePainter painter = new FakePainter();
        TerminalFrameRenderer renderer = new TerminalFrameRenderer(painter, terminal, () -> new int[]{100, 31});
        TestSupport.startThreads(renderer);

        TestSupport.awaitTrue("first paint", () -> painter.calls.size() == 1, 2000);

        // Same version: no repaint, however many ticks pass.
        Thread.sleep(400);
        assertEquals(1, painter.calls.size(), "an unchanged frame must not be repainted");

        // New version: exactly one more paint.
        memory.getFrameVersion().set(2);
        TestSupport.awaitTrue("second paint", () -> painter.calls.size() == 2, 2000);

        renderer.stop();

        // Status row is the last terminal row; the image gets the rest.
        int[] first = painter.calls.get(0);
        assertEquals(100, first[0], "full terminal width");
        assertEquals(30, first[1], "one row reserved for the status line");
    }

    @Test
    void writesStatusLineAndFrameBytes() throws Exception {
        memory.getComposedImage().set(image(32, 32));
        memory.getFrameVersion().set(1);

        TerminalFrameRenderer renderer = new TerminalFrameRenderer(
                new FakePainter(), terminal, () -> new int[]{80, 24});
        TestSupport.startThreads(renderer);

        // The status line is written after the frame, so wait for the end of it.
        TestSupport.awaitTrue("painted", () -> out.toString(StandardCharsets.UTF_8).contains("Ctrl-C to quit"),
                2000);
        renderer.stop();

        String written = out.toString(StandardCharsets.UTF_8);
        assertTrue(written.contains("PAINTED 80x23"), written);
        assertTrue(written.contains("READ-ONLY"), "the status line states the viewer cannot send input");
        assertTrue(written.contains("32x32"), "status shows the source image size");
    }

    @Test
    void survivesAPainterFailure() throws Exception {
        memory.getComposedImage().set(image(16, 16));
        memory.getFrameVersion().set(1);

        TerminalFrameRenderer renderer = new TerminalFrameRenderer(
                new BrokenPainter(), terminal, () -> new int[]{80, 24});
        TestSupport.startThreads(renderer);

        TestSupport.awaitTrue("the failure is counted, not fatal",
                () -> renderer.health().errors() >= 1, 3000);
        assertTrue(renderer.health().alive(), "a bad painter must not kill the renderer loop");
        assertNotNull(renderer.lastPaintError(), "the reason must be available, not just a counter");

        // The failure is shown in the status line: stderr inside the alt screen is
        // invisible, because the next repaint wipes it.
        String written = out.toString(StandardCharsets.UTF_8);
        assertTrue(written.contains("PAINT FAILED"), written);
        assertTrue(written.contains("chafa is not installed"), written);
        assertTrue(written.contains("-chafaFormat symbols"), "points at the likely fix");

        // A failed frame is dropped, not retried every tick.
        long errorsAfterFirst = renderer.health().errors();
        Thread.sleep(500);
        assertEquals(errorsAfterFirst, renderer.health().errors(),
                "the same frame must not be retried over and over");
        renderer.stop();
    }

    @Test
    void waitsForTheFirstComposedImage() throws Exception {
        memory.getFrameVersion().set(1); // frame announced, nothing composed yet

        FakePainter painter = new FakePainter();
        TerminalFrameRenderer renderer = new TerminalFrameRenderer(painter, terminal, () -> new int[]{80, 24});
        TestSupport.startThreads(renderer);

        Thread.sleep(300);
        assertEquals(0, painter.calls.size(), "nothing to paint yet");

        memory.getComposedImage().set(image(8, 8));
        TestSupport.awaitTrue("paints once the image exists", () -> painter.calls.size() == 1, 2000);
        renderer.stop();
    }

    private static BufferedImage image(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }
}
