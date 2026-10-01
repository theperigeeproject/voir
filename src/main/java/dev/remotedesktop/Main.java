package dev.remotedesktop;

/**
 * Entry point dispatching between server and client modes.
 *
 * <p>Usage: {@code -server} or {@code -client}.</p>
 */
public class Main {

    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            return;
        }

        switch (args[0]) {
            case "-server":
                dev.remotedesktop.server.Main.main(args);
                break;
            case "-client":
                dev.remotedesktop.client.Main.main(args);
                break;
            default:
                printUsage();
        }
    }

    private static void printUsage() {
        System.out.println("Usage: java -jar voir.jar <-server|-client>");
    }
}
