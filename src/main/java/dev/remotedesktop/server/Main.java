package dev.remotedesktop.server;

public class Main {

    public static void main(String[] args) {
        System.out.println("Voir server starting...");

        Memory memory = Memory.getInstance();

        ScreenHarvester harvester = new ScreenHarvester();
        Compressor compressor = new Compressor();
        CursorTracker cursorTracker = new CursorTracker();
        ConnectionHandler connectionHandler = new ConnectionHandler();

        Thread harvesterThread = new Thread(harvester::run, "screen-harvester");
        Thread compressorThread = new Thread(compressor::run, "compressor");
        Thread cursorThread = new Thread(cursorTracker::run, "cursor-tracker");
        Thread connectionThread = new Thread(connectionHandler::run, "connection-handler");

        harvesterThread.setDaemon(true);
        compressorThread.setDaemon(true);
        cursorThread.setDaemon(true);
        connectionThread.setDaemon(true);

        harvesterThread.start();
        compressorThread.start();
        cursorThread.start();
        connectionThread.start();

        System.out.println("Server running. Press Ctrl+C to stop.");

        while (!memory.getKillswitch().get()) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        System.out.println("Server shutting down.");
    }
}
