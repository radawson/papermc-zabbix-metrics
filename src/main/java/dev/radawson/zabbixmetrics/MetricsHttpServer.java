package dev.radawson.zabbixmetrics;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Local HTTP server. Request threads only read the supplied snapshot.
 */
public final class MetricsHttpServer implements AutoCloseable {
    private static final byte[] HEALTH_OK = "{\"status\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
    private static final byte[] STARTING = "{\"status\":\"starting\"}".getBytes(StandardCharsets.UTF_8);
    private static final byte[] NOT_FOUND = "{\"status\":\"not_found\"}".getBytes(StandardCharsets.UTF_8);
    private static final byte[] METHOD_NOT_ALLOWED = "{\"status\":\"method_not_allowed\"}".getBytes(StandardCharsets.UTF_8);
    private static final byte[] ERROR = "{\"status\":\"error\"}".getBytes(StandardCharsets.UTF_8);

    private final HttpServer server;
    private final ExecutorService executor;
    private final AtomicBoolean closed = new AtomicBoolean();

    private MetricsHttpServer(HttpServer server, ExecutorService executor) {
        this.server = server;
        this.executor = executor;
    }

    public static MetricsHttpServer start(InetAddress bindAddress, int port, Supplier<MetricsSnapshot> snapshots)
            throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(bindAddress, port), 16);
        ExecutorService executor = Executors.newFixedThreadPool(2, daemonFactory());
        server.setExecutor(executor);
        server.createContext("/", exchange -> handle(exchange, snapshots));
        try {
            server.start();
        } catch (RuntimeException exception) {
            server.stop(0);
            executor.shutdownNow();
            throw exception;
        }
        return new MetricsHttpServer(server, executor);
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public InetAddress bindAddress() {
        return server.getAddress().getAddress();
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            server.stop(0);
        } finally {
            executor.shutdownNow();
            try {
                if (!executor.awaitTermination(1, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException interrupted) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    private static void handle(HttpExchange exchange, Supplier<MetricsSnapshot> snapshots) {
        try {
            String path = exchange.getRequestURI().getPath();
            if (!"GET".equals(exchange.getRequestMethod())) {
                write(exchange, 405, METHOD_NOT_ALLOWED);
                return;
            }
            if ("/health".equals(path)) {
                write(exchange, 200, HEALTH_OK);
                return;
            }
            if ("/metrics".equals(path)) {
                MetricsSnapshot snapshot;
                try {
                    snapshot = snapshots.get();
                } catch (RuntimeException exception) {
                    write(exchange, 500, ERROR);
                    return;
                }
                if (snapshot == null) {
                    write(exchange, 503, STARTING);
                    return;
                }
                write(exchange, 200, MetricsJson.toJson(snapshot).getBytes(StandardCharsets.UTF_8));
                return;
            }
            write(exchange, 404, NOT_FOUND);
        } catch (IOException exception) {
            exchange.close();
        }
    }

    private static void write(HttpExchange exchange, int status, byte[] body) throws IOException {
        try {
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
        } finally {
            exchange.close();
        }
    }

    private static java.util.concurrent.ThreadFactory daemonFactory() {
        AtomicInteger ids = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, "papermc-metrics-http-" + ids.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
