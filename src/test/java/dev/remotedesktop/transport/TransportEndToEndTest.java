package dev.remotedesktop.transport;

import dev.remotedesktop.TestSupport;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * End-to-end test of the transport roles ({@link ServerTransport} +
 * {@link ClientTransport}) over a real TCP loopback connection.
 */
class TransportEndToEndTest {

    @Test
    void clientConnectsToServerAndRelaysBytesBothWays() throws Exception {
        ServerTransport server = new ServerTransport(0);
        int port = server.getPort();
        ClientTransport client = new ClientTransport("localhost", port, 50);

        TestSupport.startThreads(server, client);
        client.connect();

        try {
            TestSupport.awaitTrue("server accepted", () -> server.current() != null, 5000);
            TestSupport.awaitTrue("client connected", () -> client.current() != null, 5000);

            Transport serverSide = server.current();
            Transport clientSide = client.current();

            // client -> server
            clientSide.getOutputStream().write("ping".getBytes(StandardCharsets.US_ASCII));
            clientSide.getOutputStream().flush();
            byte[] buf = new byte[4];
            int n = serverSide.getInputStream().read(buf);
            assertEquals(4, n);
            assertEquals("ping", new String(buf, StandardCharsets.US_ASCII));

            // server -> client
            serverSide.getOutputStream().write("pong".getBytes(StandardCharsets.US_ASCII));
            serverSide.getOutputStream().flush();
            n = clientSide.getInputStream().read(buf);
            assertEquals(4, n);
            assertEquals("pong", new String(buf, StandardCharsets.US_ASCII));
        } finally {
            server.stop();
            client.stop();
            server.close();
            client.close();
        }
    }
}
