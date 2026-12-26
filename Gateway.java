import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class Gateway {
    static class Window {
        private final int limit;
        private long start = System.nanoTime();
        private int count;
        Window(int limit) { this.limit = limit; }
        synchronized boolean take() {
            long now = System.nanoTime();
            if (now - start >= TimeUnit.MINUTES.toNanos(1)) {
                count = 0;
                start = now;
            }
            return ++count <= limit;
        }
    }

    static void send(HttpExchange x, int code, byte[] data) throws IOException {
        x.getResponseHeaders().set("Content-Type", "application/octet-stream");
        x.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        x.sendResponseHeaders(code, code == 204 || code == 304 ? -1 : data.length);
        try (OutputStream out = x.getResponseBody()) {
            if (code != 204 && code != 304) out.write(data);
        }
    }

    static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    static void forward(HttpExchange x, int port, Window quota) throws IOException {
        if (!"GET".equals(x.getRequestMethod())) { send(x,405,bytes("GET only")); return; }
        String path = x.getRequestURI().getRawPath();
        if ("/health".equals(path)) { send(x,200,bytes("ok")); return; }
        if (!path.matches("/api/[a-zA-Z0-9_~-]+(/[a-zA-Z0-9_~-]+)*")) {
            send(x,404,bytes("unknown route")); return;
        }
        if (!quota.take()) { send(x,429,bytes("try next minute")); return; }
        String query = x.getRequestURI().getRawQuery();
        URL url = new URL("http", "127.0.0.1", port,
                path.substring(4) + (query == null ? "" : "?" + query));
        HttpURLConnection conn = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(1500);
        conn.setReadTimeout(3000);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int status;
        try {
            status = conn.getResponseCode();
            if (status >= 300 && status < 400) { send(x,502,bytes("redirect blocked")); return; }
            try (InputStream in = status >= 400 ? conn.getErrorStream() : conn.getInputStream()) {
                byte[] block = new byte[8192];
                if (in != null) {
                    for (int n; (n = in.read(block)) != -1;) {
                        if (body.size() + n > 1048576) throw new IOException("size limit");
                        body.write(block, 0, n);
                    }
                }
            }
        } catch (SocketTimeoutException e) {
            send(x,504,bytes("timeout")); return;
        } catch (IOException e) {
            send(x,502,bytes("bad upstream")); return;
        } finally { conn.disconnect(); }
        send(x, status, body.toByteArray());
    }

    static HttpServer start(int port, int upstream, int limit, Executor executor) throws IOException {
        if (upstream < 1 || upstream > 65535 || port == upstream || limit < 1)
            throw new IllegalArgumentException("use two distinct ports and a positive quota");
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 32);
        Window window = new Window(limit);
        server.createContext("/", x -> {
            try { forward(x, upstream, window); }
            finally { x.close(); }
        });
        server.setExecutor(executor);
        server.start();
        return server;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) throw new IllegalArgumentException("Gateway PORT UPSTREAM_PORT REQUESTS_PER_MINUTE");
        HttpServer server = start(Integer.parseInt(args[0]), Integer.parseInt(args[1]),
                                  Integer.parseInt(args[2]), Executors.newFixedThreadPool(4));
        System.out.println("Listening on " + server.getAddress());
    }
}
