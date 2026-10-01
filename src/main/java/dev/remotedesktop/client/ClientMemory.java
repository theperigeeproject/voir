package dev.remotedesktop.client;

import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Singleton holding the client-side received image buffers.
 */
public final class ClientMemory {

    private static final ClientMemory INSTANCE = new ClientMemory();

    /** Raw JPEG bytes received from the server. */
    private final AtomicReference<byte[]> rawImage = new AtomicReference<>();

    /** Decoded image (JPEG -> BufferedImage). */
    private final AtomicReference<BufferedImage> decodedImage = new AtomicReference<>();

    /** Composed image with cursor drawn on top. */
    private final AtomicReference<BufferedImage> composedImage = new AtomicReference<>();

    /** Cursor position (native coordinates). */
    private final AtomicInteger cursorX = new AtomicInteger(0);
    private final AtomicInteger cursorY = new AtomicInteger(0);

    private ClientMemory() {
    }

    public static ClientMemory getInstance() {
        return INSTANCE;
    }

    public AtomicReference<byte[]> getRawImage() {
        return rawImage;
    }

    public AtomicReference<BufferedImage> getDecodedImage() {
        return decodedImage;
    }

    public AtomicReference<BufferedImage> getComposedImage() {
        return composedImage;
    }

    public AtomicInteger getCursorX() {
        return cursorX;
    }

    public AtomicInteger getCursorY() {
        return cursorY;
    }
}
