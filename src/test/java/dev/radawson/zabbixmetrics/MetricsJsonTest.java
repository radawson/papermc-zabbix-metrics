package dev.radawson.zabbixmetrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetricsJsonTest {
    @Test
    void serializesTheMetricsDocument() {
        MetricsSnapshot snapshot = sample();
        String json = MetricsJson.toJson(snapshot);
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        assertEquals("ok", root.get("status").getAsString());
        assertEquals(1_700_000_000_000L, root.get("timestamp_epoch_ms").getAsLong());
        assertEquals("Paper 26.3", root.get("server_version").getAsString());
        assertEquals("1.21.11", root.get("minecraft_version").getAsString());
        assertEquals(120L, root.get("uptime_seconds").getAsLong());
        assertEquals(20d, root.getAsJsonObject("tps").get("1m").getAsDouble());
        assertEquals(19.5d, root.getAsJsonObject("tps").get("5m").getAsDouble());
        assertEquals(19d, root.getAsJsonObject("tps").get("15m").getAsDouble());
        assertEquals(12.25d, root.getAsJsonObject("mspt").get("avg").getAsDouble());
        assertEquals(40d, root.getAsJsonObject("mspt").get("p95").getAsDouble());
        assertEquals(3, root.getAsJsonObject("players").get("online").getAsInt());
        assertEquals(40, root.getAsJsonObject("players").get("max").getAsInt());
        assertEquals(150, root.get("total_loaded_chunks").getAsInt());
        assertEquals(70, root.get("total_entities").getAsInt());

        JsonArray worlds = root.getAsJsonArray("worlds");
        assertEquals(2, worlds.size());
        assertEquals("a\"b\\c\n", worlds.get(0).getAsJsonObject().get("name").getAsString());
        assertEquals(100, worlds.get(0).getAsJsonObject().get("loaded_chunks").getAsInt());
        assertEquals(50, worlds.get(0).getAsJsonObject().get("entities").getAsInt());
        assertEquals(2, worlds.get(0).getAsJsonObject().get("players").getAsInt());
        assertEquals("world_nether", worlds.get(1).getAsJsonObject().get("name").getAsString());

        JsonObject jvm = root.getAsJsonObject("jvm");
        assertEquals(512L, jvm.get("heap_used_bytes").getAsLong());
        assertEquals(1024L, jvm.get("heap_committed_bytes").getAsLong());
        assertEquals(2048L, jvm.get("heap_max_bytes").getAsLong());
        assertEquals(25.5d, jvm.get("heap_used_pct").getAsDouble());
        assertEquals(64L, jvm.get("non_heap_used_bytes").getAsLong());
        assertEquals(9L, jvm.get("gc_total_count").getAsLong());
        assertEquals(30L, jvm.get("gc_total_time_ms").getAsLong());
        assertEquals("G1 Young", jvm.getAsJsonArray("gc").get(0).getAsJsonObject().get("name").getAsString());
        assertEquals(7L, jvm.getAsJsonArray("gc").get(0).getAsJsonObject().get("count").getAsLong());
        assertEquals(12L, jvm.getAsJsonArray("gc").get(0).getAsJsonObject().get("time_ms").getAsLong());
        assertFalse(json.contains("NaN"));
        assertFalse(json.contains("Infinity"));
        assertTrue(json.contains("\\\""));
    }

    @Test
    void nonFiniteNumbersBecomeZero() {
        MetricsSnapshot snapshot = new MetricsSnapshot(
                "ok",
                1L,
                "v",
                "mc",
                0L,
                new MetricsSnapshot.Tps(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY),
                new MetricsSnapshot.Mspt(Double.NaN, 1d),
                new MetricsSnapshot.Players(0, 1),
                List.of(),
                0,
                0,
                JvmMetrics.empty()
        );
        String json = MetricsJson.toJson(snapshot);
        JsonObject tps = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("tps");
        assertEquals(0d, tps.get("1m").getAsDouble());
        assertEquals(0d, tps.get("5m").getAsDouble());
        assertEquals(0d, tps.get("15m").getAsDouble());
        assertFalse(json.contains("NaN"));
        assertTrue(json.contains("\"worlds\":[]"));
        assertTrue(json.contains("\"gc\":[]"));
    }

    private static MetricsSnapshot sample() {
        return new MetricsSnapshot(
                "ok",
                1_700_000_000_000L,
                "Paper 26.3",
                "1.21.11",
                120L,
                new MetricsSnapshot.Tps(20d, 19.5d, 19d),
                new MetricsSnapshot.Mspt(12.25d, 40d),
                new MetricsSnapshot.Players(3, 40),
                List.of(
                        new MetricsSnapshot.WorldSample("a\"b\\c\n", 100, 50, 2),
                        new MetricsSnapshot.WorldSample("world_nether", 50, 20, 1)
                ),
                150,
                70,
                new JvmMetrics(
                        512L,
                        1024L,
                        2048L,
                        25.5d,
                        64L,
                        9L,
                        30L,
                        List.of(new JvmMetrics.Gc("G1 Young", 7L, 12L), new JvmMetrics.Gc("G1 Old", 2L, 18L))
                )
        );
    }
}
