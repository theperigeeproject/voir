package dev.remotedesktop.client;

import dev.remotedesktop.LoopRunner;

public class Main {

    public static void main(String[] args) {
        System.out.println("Voir client starting...");

        ClientConnection connection = new ClientConnection();
        ImageDecoder decoder = new ImageDecoder();
        Heartbeat heartbeat = new Heartbeat(connection);

        Thread connectionThread = new Thread(connection::run, "client-connection");
        Thread decoderThread = new Thread(decoder::run, "image-decoder");
        Thread heartbeatThread = new Thread(heartbeat::run, "heartbeat");

        connectionThread.setDaemon(true);
        decoderThread.setDaemon(true);
        heartbeatThread.setDaemon(true);

        connectionThread.start();
        decoderThread.start();
        heartbeatThread.start();

        ClientFrame frame = new ClientFrame(connection);
        frame.showFrame();

        System.out.println("Client running.");
    }
}
