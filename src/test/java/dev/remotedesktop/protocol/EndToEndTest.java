package dev.remotedesktop.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * End-to-end exchange over a real TCP loopback connection (no Robot/display).
 */
class EndToEndTest {

    @Test
    void viewerSendsDumpAndReceivesFullPack() throws Exception {
        byte[] jpeg = new byte[64];
        for (int i = 0; i < jpeg.length; i++) {
            jpeg[i] = (byte) i;
        }

        List<Command> senderCommands = new ArrayList<>();
        CountDownLatch senderGotDump = new CountDownLatch(1);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            Thread senderThread = new Thread(() -> {
                try (Socket s = serverSocket.accept()) {
                    dev.remotedesktop.sender.Receiver receiver = new dev.remotedesktop.sender.Receiver();
                    dev.remotedesktop.sender.Transmitter transmitter =
                            new dev.remotedesktop.sender.Transmitter(s.getOutputStream());
                    receiver.setCommandDispatcher(cmd -> {
                        senderCommands.add(cmd);
                        if (cmd instanceof Command.Dump) {
                            senderGotDump.countDown();
                            try {
                                transmitter.sendResolution(1920, 1080);
                                transmitter.sendDesktopResolution(1280, 720);
                                transmitter.sendSubImage(0, 0, 1280, 720, Protocol.TYPE_JPG, jpeg);
                                transmitter.sendCursor(100, 200);
                            } catch (IOException e) {
                                throw new RuntimeException(e);
                            }
                        }
                    });

                    InputStream in = s.getInputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        receiver.accept(Arrays.copyOf(buf, n));
                    }
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            });
            senderThread.start();

            List<Message> messages = new ArrayList<>();
            CountDownLatch gotFour = new CountDownLatch(4);

            try (Socket viewerSocket = new Socket("localhost", port)) {
                dev.remotedesktop.viewer.Transmitter transmitter =
                        new dev.remotedesktop.viewer.Transmitter(viewerSocket.getOutputStream());
                dev.remotedesktop.viewer.Receiver receiver = new dev.remotedesktop.viewer.Receiver();
                receiver.setMessageDispatcher(msg -> {
                    messages.add(msg);
                    gotFour.countDown();
                });

                transmitter.sendDump();

                // Read sender responses until all 4 messages arrive.
                InputStream in = viewerSocket.getInputStream();
                byte[] buf = new byte[4096];
                while (gotFour.getCount() > 0) {
                    int n = in.read(buf);
                    if (n == -1) {
                        break;
                    }
                    receiver.accept(Arrays.copyOf(buf, n));
                }

                assertTrue(gotFour.await(5, TimeUnit.SECONDS), "timed out waiting for messages");

                assertEquals(4, messages.size());

                Message.Resolution res = (Message.Resolution) messages.get(0);
                assertEquals(1920, res.x());
                assertEquals(1080, res.y());

                Message.Desktop dsp = (Message.Desktop) messages.get(1);
                assertEquals(1280, dsp.x());
                assertEquals(720, dsp.y());

                Message.SubImage scr = (Message.SubImage) messages.get(2);
                assertEquals(0, scr.x());
                assertEquals(0, scr.y());
                assertEquals(1280, scr.w());
                assertEquals(720, scr.h());
                assertEquals(Protocol.TYPE_JPG, scr.type());
                assertArrayEquals(jpeg, scr.data());

                Message.Cursor cur = (Message.Cursor) messages.get(3);
                assertEquals(100, cur.x());
                assertEquals(200, cur.y());
            }

            senderThread.join(5000);
            assertTrue(senderGotDump.await(0, TimeUnit.SECONDS), "sender never received DUMP");
            assertEquals(1, senderCommands.size());
            assertTrue(senderCommands.get(0) instanceof Command.Dump);
        }
    }
}
