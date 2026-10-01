package dev.remotedesktop.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.remotedesktop.client.ClientReceiver;
import dev.remotedesktop.client.ClientSender;
import dev.remotedesktop.server.ServerReceiver;
import dev.remotedesktop.server.ServerSender;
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
    void clientSendsDumpAndReceivesFullPack() throws Exception {
        byte[] jpeg = new byte[64];
        for (int i = 0; i < jpeg.length; i++) {
            jpeg[i] = (byte) i;
        }

        List<Command> serverCommands = new ArrayList<>();
        CountDownLatch serverGotDump = new CountDownLatch(1);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            Thread serverThread = new Thread(() -> {
                try (Socket s = serverSocket.accept()) {
                    ServerReceiver receiver = new ServerReceiver();
                    ServerSender sender = new ServerSender(s.getOutputStream());
                    receiver.setCommandDispatcher(cmd -> {
                        serverCommands.add(cmd);
                        if (cmd instanceof Command.Dump) {
                            serverGotDump.countDown();
                            try {
                                sender.sendResolution(1920, 1080);
                                sender.sendDesktopResolution(1280, 720);
                                sender.sendSubImage(0, 0, 1280, 720, Protocol.TYPE_JPG, jpeg);
                                sender.sendCursor(100, 200);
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
            serverThread.start();

            List<Message> messages = new ArrayList<>();
            CountDownLatch gotFour = new CountDownLatch(4);

            try (Socket clientSocket = new Socket("localhost", port)) {
                ClientSender sender = new ClientSender(clientSocket.getOutputStream());
                ClientReceiver receiver = new ClientReceiver();
                receiver.setMessageDispatcher(msg -> {
                    messages.add(msg);
                    gotFour.countDown();
                });

                sender.sendDump();

                // Read server responses until all 4 messages arrive.
                InputStream in = clientSocket.getInputStream();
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

            serverThread.join(5000);
            assertTrue(serverGotDump.await(0, TimeUnit.SECONDS), "server never received DUMP");
            assertEquals(1, serverCommands.size());
            assertTrue(serverCommands.get(0) instanceof Command.Dump);
        }
    }
}
