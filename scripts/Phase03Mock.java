import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;

/** Local-only fixture. Control with a file containing good/stop/invalid/missing/version/http/slow/large/exit. */
class Phase03Mock {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Pass a mode-file path");
        Path modeFile = Path.of(args[0]);
        var workers = Executors.newFixedThreadPool(2);
        HttpServer server = null;
        try {
            while (true) {
                String mode = Files.readString(modeFile).trim();
                if (mode.equals("exit")) break;
                if (mode.equals("stop")) {
                    if (server != null) { server.stop(0); server = null; System.out.println("STOPPED"); }
                } else if (server == null) {
                    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 18080), 0);
                    server.setExecutor(workers);
                    server.createContext("/health", exchange -> {
                        try {
                            String current = Files.readString(modeFile).trim();
                            System.out.println("REQUEST " + current);
                            if (current.equals("slow")) Thread.sleep(4500);
                            String body = switch (current) {
                                case "invalid" -> "not-json";
                                case "missing" -> "{\"status\":\"ok\"}";
                                case "version" -> "{\"status\":\"ok\",\"apiVersion\":\"v2\"}";
                                case "large" -> "x".repeat(5000);
                                default -> "{\"status\":\"ok\",\"apiVersion\":\"v1\"}";
                            };
                            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                            exchange.getResponseHeaders().set("Content-Type", "application/json");
                            exchange.sendResponseHeaders(current.equals("http") ? 503 : 200, bytes.length);
                            exchange.getResponseBody().write(bytes);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } catch (java.io.IOException ignored) {
                            // Expected when the client times out or the fixture stops.
                        } finally { exchange.close(); }
                    });
                    server.start();
                    System.out.println("LISTEN 127.0.0.1:18080");
                }
                Thread.sleep(100);
            }
        } finally {
            if (server != null) server.stop(0);
            workers.shutdownNow();
        }
    }
}
