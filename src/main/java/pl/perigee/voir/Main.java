package pl.perigee.voir;

import pl.perigee.voir.protocol.SuperKeyType;
import pl.perigee.voir.transport.ClientTransport;
import pl.perigee.voir.transport.ServerTransport;
import pl.perigee.voir.transport.TransportSource;

/**
 * Entry point dispatching between the two functional roles (sender / viewer)
 * and the two transport roles (server / client).
 *
 * <p>Usage: {@code java -jar voir.jar <role> <transport> [options]}</p>
 *
 * <pre>
 * role:      -sender | -viewer     who shares vs who watches
 * transport: -server | -client     who listens vs who dials
 * options:
 *   -host HOST     dial target (client only, ignored by server)
 *   -port PORT     server: listen port · client: dial port
 *   -threads N     sender: worker threads for tile compare/compress (default: CPU cores)
 *   -superkey T    sender: super-key mapping WIN|MAC|AUTO (default AUTO)
 *   -peerTimeout M sender/viewer: ms of peer silence before dropping the connection (default 20000)
 *   -terminal      viewer: render into the terminal (chafa) instead of a Swing window; read-only
 *   -chafaFormat F viewer/-terminal: chafa --format value, e.g. symbols|sixel (default: auto)
 *   -readonly      sender: ignore all remote input · viewer: watch without forwarding input
 * </pre>
 */
public class Main {

    public static void main(String[] args) {
        Args parsed = Args.parse(args);
        if (parsed == null) {
            printUsage();
            return;
        }

        TransportSource transport = buildTransport(parsed);

        switch (parsed.role) {
            case "sender":
                pl.perigee.voir.sender.Main.run(transport, parsed.threads, parsed.superKey,
                        parsed.peerTimeoutMs, parsed.readonly);
                break;
            case "viewer":
                if (parsed.terminal) {
                    pl.perigee.voir.viewer.terminal.TerminalMain.run(transport,
                            parsed.peerTimeoutMs, parsed.chafaFormat);
                } else {
                    pl.perigee.voir.viewer.Main.run(transport, parsed.peerTimeoutMs, parsed.readonly);
                }
                break;
            default:
                printUsage();
        }
    }

    private static TransportSource buildTransport(Args parsed) {
        if (parsed.transport.equals("server")) {
            return new ServerTransport(parsed.port);
        }
        return new ClientTransport(parsed.host, parsed.port);
    }

    private static void printUsage() {
        System.out.println("Usage: java -jar voir.jar <-sender|-viewer> <-server|-client> [-host HOST] [-port PORT] [-threads N] [-superkey WIN|MAC|AUTO] [-peerTimeout MS]");
        System.out.println("  -sender   this machine shares its screen");
        System.out.println("  -viewer   this machine watches/controls a sender");
        System.out.println("  -server   listen for the peer");
        System.out.println("  -client   dial the peer");
        System.out.println("  -host     dial target (client only; default localhost)");
        System.out.println("  -port     server: listen port · client: dial port (default 5069)");
        System.out.println("  -threads  sender: worker threads for tile compare/compress (default: CPU cores)");
        System.out.println("  -superkey sender: super-key mapping WIN|MAC|AUTO (default AUTO)");
        System.out.println("  -peerTimeout sender/viewer: ms of peer silence before dropping the connection (default 20000)");
        System.out.println("  -terminal viewer: render into the terminal with chafa instead of a Swing window (read-only)");
        System.out.println("  -chafaFormat viewer/-terminal: chafa --format value, e.g. symbols|sixel (default: auto-detect)");
        System.out.println("  -readonly sender/viewer: ignore all remote input (sender) or watch without forwarding input (viewer)");
    }

    /** Parsed command-line arguments. */
    static final class Args {
        String role;
        String transport;
        String host = ClientTransport.DEFAULT_HOST;
        int port = ServerTransport.DEFAULT_PORT;
        int threads = Runtime.getRuntime().availableProcessors();
        SuperKeyType superKey = SuperKeyType.AUTO;
        int peerTimeoutMs = pl.perigee.voir.sender.SenderMemory.getInstance().getPeerTimeoutMs().get();
        boolean terminal = false;
        boolean readonly = false;
        String chafaFormat = null;

        static Args parse(String[] args) {
            if (args.length < 2) {
                return null;
            }
            Args parsed = new Args();
            parsed.role = normalizeRole(args[0]);
            parsed.transport = normalizeTransport(args[1]);
            if (parsed.role == null || parsed.transport == null) {
                return null;
            }

            for (int i = 2; i < args.length; i++) {
                String flag = args[i];
                switch (flag) {
                    case "-host":
                        if (i + 1 >= args.length) {
                            return null;
                        }
                        parsed.host = args[++i];
                        break;
                    case "-port":
                        if (i + 1 >= args.length) {
                            return null;
                        }
                        try {
                            parsed.port = Integer.parseInt(args[++i]);
                        } catch (NumberFormatException e) {
                            return null;
                        }
                        break;
                    case "-threads":
                        if (i + 1 >= args.length) {
                            return null;
                        }
                        try {
                            parsed.threads = Integer.parseInt(args[++i]);
                        } catch (NumberFormatException e) {
                            return null;
                        }
                        break;
                    case "-superkey":
                        if (i + 1 >= args.length) {
                            return null;
                        }
                        parsed.superKey = SuperKeyType.parse(args[++i]);
                        if (parsed.superKey == null) {
                            return null;
                        }
                        break;
                    case "-peerTimeout":
                        if (i + 1 >= args.length) {
                            return null;
                        }
                        try {
                            parsed.peerTimeoutMs = Integer.parseInt(args[++i]);
                        } catch (NumberFormatException e) {
                            return null;
                        }
                        break;
                    case "-terminal":
                        parsed.terminal = true;
                        break;
                    case "-readonly":
                        parsed.readonly = true;
                        break;
                    case "-chafaFormat":
                        if (i + 1 >= args.length) {
                            return null;
                        }
                        parsed.chafaFormat = args[++i];
                        break;
                    default:
                        return null;
                }
            }
            return parsed;
        }

        private static String normalizeRole(String arg) {
            return switch (arg) {
                case "-sender" -> "sender";
                case "-viewer" -> "viewer";
                default -> null;
            };
        }

        private static String normalizeTransport(String arg) {
            return switch (arg) {
                case "-server" -> "server";
                case "-client" -> "client";
                default -> null;
            };
        }
    }
}
