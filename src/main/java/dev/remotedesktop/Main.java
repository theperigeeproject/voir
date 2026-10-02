package dev.remotedesktop;

/**
 * Entry point dispatching between the two functional roles: host and viewer.
 *
 * <p>Usage: {@code -host} or {@code -viewer}.</p>
 *
 * <p>Functional roles are independent of transport roles (server/client). By
 * default the host listens (server transport) and the viewer dials (client
 * transport), but each role is transport-agnostic internally.</p>
 */
public class Main {

    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            return;
        }

        switch (args[0]) {
            case "-host":
                dev.remotedesktop.host.Main.main(args);
                break;
            case "-viewer":
                dev.remotedesktop.viewer.Main.main(args);
                break;
            default:
                printUsage();
        }
    }

    private static void printUsage() {
        System.out.println("Usage: java -jar voir.jar <-host|-viewer>");
    }
}
