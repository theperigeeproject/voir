package dev.remotedesktop.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.remotedesktop.client.ClientReceiver;
import dev.remotedesktop.client.ClientSender;
import dev.remotedesktop.server.ServerReceiver;
import dev.remotedesktop.server.ServerSender;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * End-to-end protocol exchange using in-memory byte streams (no real TCP).
 */
class ProtocolExchangeTest {

    @Test
    void clientCommandsReachServerReceiver() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        ClientSender clientSender = new ClientSender(wire);

        ServerReceiver serverReceiver = new ServerReceiver();
        List<Command> commands = new ArrayList<>();
        serverReceiver.setCommandDispatcher(commands::add);

        clientSender.sendDump();
        clientSender.sendAuto();
        clientSender.sendStop();

        serverReceiver.accept(wire.toByteArray());

        assertEquals(3, commands.size());
        assertEquals(new Command.Dump(), commands.get(0));
        assertEquals(new Command.Auto(), commands.get(1));
        assertEquals(new Command.Stop(), commands.get(2));
    }

    @Test
    void inputCommandsRoundTrip() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        ClientSender clientSender = new ClientSender(wire);

        ServerReceiver serverReceiver = new ServerReceiver();
        List<Command> commands = new ArrayList<>();
        serverReceiver.setCommandDispatcher(commands::add);

        clientSender.sendMove(100, 200);
        clientSender.sendLeftDown();
        clientSender.sendLeftUp();
        clientSender.sendRightDown();
        clientSender.sendRightUp();
        clientSender.sendKeyDown(65);
        clientSender.sendKeyUp(65);
        clientSender.sendKeyPress(66);

        serverReceiver.accept(wire.toByteArray());

        assertEquals(8, commands.size());
        assertEquals(new Command.Move(100, 200), commands.get(0));
        assertEquals(new Command.MouseButton(Command.Button.LEFT, true), commands.get(1));
        assertEquals(new Command.MouseButton(Command.Button.LEFT, false), commands.get(2));
        assertEquals(new Command.MouseButton(Command.Button.RIGHT, true), commands.get(3));
        assertEquals(new Command.MouseButton(Command.Button.RIGHT, false), commands.get(4));
        assertEquals(new Command.Key(Command.KeyAction.DOWN, 65), commands.get(5));
        assertEquals(new Command.Key(Command.KeyAction.UP, 65), commands.get(6));
        assertEquals(new Command.Key(Command.KeyAction.PRESS, 66), commands.get(7));
    }

    @Test
    void scrollAndSettingsCommandsRoundTrip() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        ClientSender clientSender = new ClientSender(wire);

        ServerReceiver serverReceiver = new ServerReceiver();
        List<Command> commands = new ArrayList<>();
        serverReceiver.setCommandDispatcher(commands::add);

        clientSender.sendScroll(-3);
        clientSender.sendSetTileSize(64);
        clientSender.sendSetCodec(Command.Codec.PNG);
        clientSender.sendSetCodec(Command.Codec.JPG);
        clientSender.sendSetCodec(Command.Codec.MIXED);

        serverReceiver.accept(wire.toByteArray());

        assertEquals(5, commands.size());
        assertEquals(new Command.Scroll(-3), commands.get(0));
        assertEquals(new Command.SetTileSize(64), commands.get(1));
        assertEquals(new Command.SetCodec(Command.Codec.PNG), commands.get(2));
        assertEquals(new Command.SetCodec(Command.Codec.JPG), commands.get(3));
        assertEquals(new Command.SetCodec(Command.Codec.MIXED), commands.get(4));
    }

    @Test
    void serverMessagesReachClientReceiver() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        ServerSender serverSender = new ServerSender(wire);

        ClientReceiver clientReceiver = new ClientReceiver();
        List<Message> messages = new ArrayList<>();
        clientReceiver.setMessageDispatcher(messages::add);

        serverSender.sendCursor(10, 20);
        serverSender.sendResolution(1920, 1080);
        serverSender.sendDesktopResolution(1280, 720);

        clientReceiver.accept(wire.toByteArray());

        assertEquals(3, messages.size());

        Message.Cursor cur = (Message.Cursor) messages.get(0);
        assertEquals(10, cur.x());
        assertEquals(20, cur.y());

        Message.Resolution res = (Message.Resolution) messages.get(1);
        assertEquals(1920, res.x());
        assertEquals(1080, res.y());

        Message.Desktop dsp = (Message.Desktop) messages.get(2);
        assertEquals(1280, dsp.x());
        assertEquals(720, dsp.y());
    }

    @Test
    void subImageRoundTripsWithBinaryData() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        ServerSender serverSender = new ServerSender(wire);

        ClientReceiver clientReceiver = new ClientReceiver();
        List<Message> messages = new ArrayList<>();
        clientReceiver.setMessageDispatcher(messages::add);

        byte[] jpeg = new byte[256];
        for (int i = 0; i < jpeg.length; i++) {
            jpeg[i] = (byte) (i - 128);
        }

        serverSender.sendSubImage(100, 50, 320, 240, Protocol.TYPE_JPG, jpeg);

        clientReceiver.accept(wire.toByteArray());

        assertEquals(1, messages.size());
        Message.SubImage scr = (Message.SubImage) messages.get(0);
        assertEquals(100, scr.x());
        assertEquals(50, scr.y());
        assertEquals(320, scr.w());
        assertEquals(240, scr.h());
        assertEquals(Protocol.TYPE_JPG, scr.type());
        assertArrayEquals(jpeg, scr.data());
    }

    @Test
    void unknownMessageIsIgnored() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        FrameEncoder encoder = new FrameEncoder();
        ClientReceiver clientReceiver = new ClientReceiver();
        List<Message> messages = new ArrayList<>();
        clientReceiver.setMessageDispatcher(messages::add);

        wire.write(encoder.encode("XYZ:1:2".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        clientReceiver.accept(wire.toByteArray());

        assertEquals(0, messages.size());
    }

    @Test
    void malformedSubImageIsIgnored() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        FrameEncoder encoder = new FrameEncoder();
        ClientReceiver clientReceiver = new ClientReceiver();
        List<Message> messages = new ArrayList<>();
        clientReceiver.setMessageDispatcher(messages::add);

        wire.write(encoder.encode("SCR:not:numbers:here".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        clientReceiver.accept(wire.toByteArray());

        assertEquals(0, messages.size());
    }
}
