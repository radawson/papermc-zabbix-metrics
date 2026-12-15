package dev.radawson.zabbixmetrics;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(value = 10, unit = TimeUnit.SECONDS)
class MetricsHttpServerTest {
    @Test
    void servesHealthAndMetricsFromTheCurrentSnapshot() throws Exception {
        AtomicReference<MetricsSnapshot> published = new AtomicReference<>(snapshot(10L));
        AtomicInteger reads = new AtomicInteger();
        try (MetricsHttpServer server = MetricsHttpServer.start(
                InetAddress.getByName("127.0.0.1"),
                0,
                () -> {
                    reads.incrementAndGet();
                    return published.get();
                }
        )) {
            assertTrue(server.bindAddress().isLoopbackAddress());
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

            HttpResponse<String> health = send(client, server.port(), "/health");
            assertEquals(200, health.statusCode());
            assertEquals("{\"status\":\"ok\"}", health.body());
            assertTrue(health.headers().firstValue("content-type").orElse("").startsWith("application/json"));
            assertEquals(0, reads.get());

            HttpResponse<String> metrics = send(client, server.port(), "/metrics?unused=1");
            assertEquals(200, metrics.statusCode());
            assertEquals(10L, JsonParser.parseString(metrics.body()).getAsJsonObject().get("timestamp_epoch_ms").getAsLong());
            assertEquals(
                    "WorldEdit",
                    JsonParser.parseString(metrics.body()).getAsJsonObject()
                            .getAsJsonArray("plugins").get(0).getAsJsonObject().get("name").getAsString()
            );
            assertEquals(20d, JsonParser.parseString(metrics.body()).getAsJsonObject().getAsJsonObject("tps").get("1m").getAsDouble());
            assertEquals(1, reads.get());

            published.set(snapshot(20L));
            HttpResponse<String> updated = send(client, server.port(), "/metrics");
            assertEquals(20L, JsonParser.parseString(updated.body()).getAsJsonObject().get("timestamp_epoch_ms").getAsLong());

            assertEquals(404, send(client, server.port(), "/other").statusCode());
            assertEquals(405, post(client, server.port(), "/metrics").statusCode());
        }
    }

    @Test
    void missingSnapshotAndFailingSupplierDoNotTouchBukkitTypes() throws Exception {
        try (MetricsHttpServer starting = MetricsHttpServer.start(InetAddress.getByName("127.0.0.1"), 0, () -> null)) {
            HttpResponse<String> response = send(client(), starting.port(), "/metrics");
            assertEquals(503, response.statusCode());
            assertEquals("{\"status\":\"starting\"}", response.body());
        }
        try (MetricsHttpServer failing = MetricsHttpServer.start(InetAddress.getByName("127.0.0.1"), 0, () -> {
            throw new IllegalStateException("boom");
        })) {
            HttpResponse<String> response = send(client(), failing.port(), "/metrics");
            assertEquals(500, response.statusCode());
            assertEquals("{\"status\":\"error\"}", response.body());
        }
    }

    @Test
    void stopReturnsQuicklyAndReleasesThePort() throws Exception {
        MetricsHttpServer server = MetricsHttpServer.start(InetAddress.getByName("127.0.0.1"), 0, () -> snapshot(1L));
        int port = server.port();
        long started = System.nanoTime();
        server.close();
        server.close();
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        assertTrue(elapsedMs < 2000, "stop took " + elapsedMs + "ms");
        HttpClient client = client();
        assertThrows(Exception.class, () -> send(client, port, "/health"));
    }

    private static HttpClient client() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    }

    private static HttpResponse<String> send(HttpClient client, int port, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, int port, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(2))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static MetricsSnapshot snapshot(long timestamp) {
        return new MetricsSnapshot(
                "ok",
                timestamp,
                "Paper",
                "mc",
                1L,
                new MetricsSnapshot.Tps(20d, 20d, 20d),
                new MetricsSnapshot.Mspt(5d, 8d),
                new MetricsSnapshot.Players(1, 20),
                List.of(new MetricsSnapshot.WorldSample("world", 4, 2, 1)),
                4,
                2,
                JvmMetrics.empty(),
                List.of(new MetricsSnapshot.PluginSample("WorldEdit", "7.3.0", true)),
                MetricsSnapshot.ServerInfo.empty()
        );
    }
}
