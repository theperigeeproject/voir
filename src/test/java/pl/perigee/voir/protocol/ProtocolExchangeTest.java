package pl.perigee.voir.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * End-to-end protocol exchange using in-memory byte streams (no real TCP).
 *
 * <p>Viewer → sender commands use {@code viewer.Transmitter}/
 * {@code sender.Receiver}; sender → viewer messages use
 * {@code sender.Transmitter}/{@code viewer.Receiver}.</p>
 */
class ProtocolExchangeTest {

    @Test
    void viewerCommandsReachSenderReceiver() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        pl.perigee.voir.viewer.Transmitter viewerTransmitter = new pl.perigee.voir.viewer.Transmitter(wire);

        pl.perigee.voir.sender.Receiver senderReceiver = new pl.perigee.voir.sender.Receiver();
        List<Command> commands = new ArrayList<>();
        senderReceiver.setCommandDispatcher(commands::add);

        viewerTransmitter.sendDump();
        viewerTransmitter.sendAuto();
        viewerTransmitter.sendStop();

        senderReceiver.accept(wire.toByteArray());

        assertEquals(3, commands.size());
        assertEquals(new Command.Dump(), commands.get(0));
        assertEquals(new Command.Auto(), commands.get(1));
        assertEquals(new Command.Stop(), commands.get(2));
    }

    @Test
    void inputCommandsRoundTrip() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        pl.perigee.voir.viewer.Transmitter viewerTransmitter = new pl.perigee.voir.viewer.Transmitter(wire);

        pl.perigee.voir.sender.Receiver senderReceiver = new pl.perigee.voir.sender.Receiver();
        List<Command> commands = new ArrayList<>();
        senderReceiver.setCommandDispatcher(commands::add);

        viewerTransmitter.sendMove(100, 200);
        viewerTransmitter.sendLeftDown();
        viewerTransmitter.sendLeftUp();
        viewerTransmitter.sendRightDown();
        viewerTransmitter.sendRightUp();
        viewerTransmitter.sendKeyDown(65);
        viewerTransmitter.sendKeyUp(65);
        viewerTransmitter.sendKeyPress(66);

        senderReceiver.accept(wire.toByteArray());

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
        pl.perigee.voir.viewer.Transmitter viewerTransmitter = new pl.perigee.voir.viewer.Transmitter(wire);

        pl.perigee.voir.sender.Receiver senderReceiver = new pl.perigee.voir.sender.Receiver();
        List<Command> commands = new ArrayList<>();
        senderReceiver.setCommandDispatcher(commands::add);

        viewerTransmitter.sendScroll(-3);
        viewerTransmitter.sendSetTileSize(64);
        viewerTransmitter.sendSetCodec(Command.Codec.PNG);
        viewerTransmitter.sendSetCodec(Command.Codec.JPG);
        viewerTransmitter.sendSetCodec(Command.Codec.MIXED_SIZE);
        viewerTransmitter.sendSetCodec(Command.Codec.MIXED_TIME);
        viewerTransmitter.sendSetThreads(8);

        senderReceiver.accept(wire.toByteArray());

        assertEquals(7, commands.size());
        assertEquals(new Command.Scroll(-3), commands.get(0));
        assertEquals(new Command.SetTileSize(64), commands.get(1));
        assertEquals(new Command.SetCodec(Command.Codec.PNG), commands.get(2));
        assertEquals(new Command.SetCodec(Command.Codec.JPG), commands.get(3));
        assertEquals(new Command.SetCodec(Command.Codec.MIXED_SIZE), commands.get(4));
        assertEquals(new Command.SetCodec(Command.Codec.MIXED_TIME), commands.get(5));
        assertEquals(new Command.SetThreads(8), commands.get(6));
    }

    @Test
    void bareMixedCodecIsNotAccepted() throws IOException {
        // The ambiguous token is gone: only the two explicit mixed modes parse.
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        FrameEncoder encoder = new FrameEncoder();
        pl.perigee.voir.sender.Receiver senderReceiver = new pl.perigee.voir.sender.Receiver();
        List<Command> commands = new ArrayList<>();
        senderReceiver.setCommandDispatcher(commands::add);

        wire.write(encoder.encode((Protocol.SETCODEC + "MIXED").getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        senderReceiver.accept(wire.toByteArray());

        assertEquals(0, commands.size());
    }

    @Test
    void qualityAndIntervalCommandsRoundTrip() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        pl.perigee.voir.viewer.Transmitter viewerTransmitter = new pl.perigee.voir.viewer.Transmitter(wire);

        pl.perigee.voir.sender.Receiver senderReceiver = new pl.perigee.voir.sender.Receiver();
        List<Command> commands = new ArrayList<>();
        senderReceiver.setCommandDispatcher(commands::add);

        viewerTransmitter.sendSetQuality(42);
        viewerTransmitter.sendSetHarvestInterval(333);
        viewerTransmitter.sendSetCompressInterval(222);
        viewerTransmitter.sendSetCursorInterval(11);

        senderReceiver.accept(wire.toByteArray());

        assertEquals(4, commands.size());
        assertEquals(new Command.SetQuality(42), commands.get(0));
        assertEquals(new Command.SetHarvestInterval(333), commands.get(1));
        assertEquals(new Command.SetCompressInterval(222), commands.get(2));
        assertEquals(new Command.SetCursorInterval(11), commands.get(3));
    }

    @Test
    void senderMessagesReachViewerReceiver() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        pl.perigee.voir.sender.Transmitter senderTransmitter = new pl.perigee.voir.sender.Transmitter(wire);

        pl.perigee.voir.viewer.Receiver viewerReceiver = new pl.perigee.voir.viewer.Receiver();
        List<Message> messages = new ArrayList<>();
        viewerReceiver.setMessageDispatcher(messages::add);

        senderTransmitter.sendCursor(10, 20);
        senderTransmitter.sendResolution(1920, 1080);
        senderTransmitter.sendDesktopResolution(1280, 720);

        viewerReceiver.accept(wire.toByteArray());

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
        pl.perigee.voir.sender.Transmitter senderTransmitter = new pl.perigee.voir.sender.Transmitter(wire);

        pl.perigee.voir.viewer.Receiver viewerReceiver = new pl.perigee.voir.viewer.Receiver();
        List<Message> messages = new ArrayList<>();
        viewerReceiver.setMessageDispatcher(messages::add);

        byte[] jpeg = new byte[256];
        for (int i = 0; i < jpeg.length; i++) {
            jpeg[i] = (byte) (i - 128);
        }

        senderTransmitter.sendSubImage(100, 50, 320, 240, Protocol.TYPE_JPG, jpeg);

        viewerReceiver.accept(wire.toByteArray());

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
        pl.perigee.voir.viewer.Receiver viewerReceiver = new pl.perigee.voir.viewer.Receiver();
        List<Message> messages = new ArrayList<>();
        viewerReceiver.setMessageDispatcher(messages::add);

        wire.write(encoder.encode("XYZ:1:2".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        viewerReceiver.accept(wire.toByteArray());

        assertEquals(0, messages.size());
    }

    @Test
    void malformedSubImageIsIgnored() throws IOException {
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        FrameEncoder encoder = new FrameEncoder();
        pl.perigee.voir.viewer.Receiver viewerReceiver = new pl.perigee.voir.viewer.Receiver();
        List<Message> messages = new ArrayList<>();
        viewerReceiver.setMessageDispatcher(messages::add);

        wire.write(encoder.encode("SCR:not:numbers:here".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        viewerReceiver.accept(wire.toByteArray());

        assertEquals(0, messages.size());
    }
}
