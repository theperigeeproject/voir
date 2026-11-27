package pl.perigee.voir.protocol;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The DEBUG request and the DBG report travel as ordinary protocol frames. */
class DebugChannelTest {

    @Test
    void debugCommandReachesSenderReceiver() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        new pl.perigee.voir.viewer.Transmitter(wire).sendDebug();

        pl.perigee.voir.sender.Receiver receiver = new pl.perigee.voir.sender.Receiver();
        List<Command> commands = new ArrayList<>();
        receiver.setCommandDispatcher(commands::add);

        receiver.accept(wire.toByteArray());

        assertEquals(1, commands.size());
        assertInstanceOf(Command.Debug.class, commands.get(0));
    }

    @Test
    void pongRoundTrips() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        new pl.perigee.voir.sender.Transmitter(wire).sendPong();

        pl.perigee.voir.viewer.Receiver receiver = new pl.perigee.voir.viewer.Receiver();
        List<Message> messages = new ArrayList<>();
        receiver.setMessageDispatcher(messages::add);

        receiver.accept(wire.toByteArray());

        assertEquals(1, messages.size());
        assertInstanceOf(Message.Pong.class, messages.get(0));
    }

    @Test
    void multiLineReportReachesViewerReceiver() throws IOException {
        String report = "VOIR SENDER DEBUG now\n-- settings\ncodec=JPG tile=256\n-- loops\n"
                + "compressor alive=true iterations=42 errors=0\n";

        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        new pl.perigee.voir.sender.Transmitter(wire).sendDebug(report);

        pl.perigee.voir.viewer.Receiver receiver = new pl.perigee.voir.viewer.Receiver();
        List<Message> messages = new ArrayList<>();
        receiver.setMessageDispatcher(messages::add);

        receiver.accept(wire.toByteArray());

        assertEquals(1, messages.size());
        Message.Debug debug = assertInstanceOf(Message.Debug.class, messages.get(0));
        assertEquals(report, debug.text());
        assertTrue(debug.text().contains("-- loops"));
    }
}
