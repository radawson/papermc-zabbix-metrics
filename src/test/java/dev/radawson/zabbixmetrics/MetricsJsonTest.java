package dev.radawson.zabbixmetrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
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

        assertEquals(2, root.get("plugins_total").getAsInt());
        assertEquals(1, root.get("plugins_enabled").getAsInt());
        assertEquals(1, root.get("plugins_disabled").getAsInt());
        JsonArray plugins = root.getAsJsonArray("plugins");
        assertEquals(2, plugins.size());
        assertEquals("Essentials", plugins.get(0).getAsJsonObject().get("name").getAsString());
        assertEquals("2.21.0", plugins.get(0).getAsJsonObject().get("version").getAsString());
        assertTrue(plugins.get(0).getAsJsonObject().get("enabled").getAsBoolean());
        assertEquals("1.21", plugins.get(0).getAsJsonObject().get("api_version").getAsString());
        assertEquals("Vault", plugins.get(0).getAsJsonObject().getAsJsonArray("depends").get(0).getAsString());
        assertEquals("EssentialsX.jar", plugins.get(0).getAsJsonObject().get("file").getAsString());
        assertEquals(1, plugins.get(0).getAsJsonObject().get("compatible").getAsInt());
        assertEquals("a\"b\\c\n", plugins.get(1).getAsJsonObject().get("name").getAsString());
        assertEquals("1\t2", plugins.get(1).getAsJsonObject().get("version").getAsString());
        assertFalse(plugins.get(1).getAsJsonObject().get("enabled").getAsBoolean());
        assertEquals("", plugins.get(1).getAsJsonObject().get("api_version").getAsString());
        assertEquals("a\"b", plugins.get(1).getAsJsonObject().getAsJsonArray("depends").get(0).getAsString());
        assertEquals("", plugins.get(1).getAsJsonObject().get("file").getAsString());
        assertEquals(-1, plugins.get(1).getAsJsonObject().get("compatible").getAsInt());
        assertEquals(
                List.of("name", "version", "enabled", "api_version", "depends", "file", "compatible"),
                new ArrayList<>(plugins.get(0).getAsJsonObject().keySet())
        );
        JsonObject server = root.getAsJsonObject("server");
        assertEquals("Paper", server.get("software").getAsString());
        assertEquals("26.3-273-main@a1b2c3d (2026-12-01T00:00:00Z)", server.get("server_version").getAsString());
        assertEquals("1.21.11", server.get("mc_version").getAsString());
        assertEquals("26.3", server.get("api_version").getAsString());
        assertEquals(
                List.of("software", "server_version", "mc_version", "api_version"),
                new ArrayList<>(server.keySet())
        );
        assertTrue(json.contains("\"enabled\":true"));
        assertTrue(json.contains("\"enabled\":false"));
        assertFalse(json.contains("\"enabled\":\"true\""));
        assertFalse(json.contains("NaN"));
        assertFalse(json.contains("Infinity"));
        assertTrue(json.contains("\\\""));
    }

    @Test
    void keepsExistingMetricsFieldsWhenPluginsArePresent() {
        String json = MetricsJson.toJson(sample());
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        assertEquals(
                List.of(
                        "status",
                        "timestamp_epoch_ms",
                        "server_version",
                        "minecraft_version",
                        "uptime_seconds",
                        "tps",
                        "mspt",
                        "players",
                        "worlds",
                        "total_loaded_chunks",
                        "total_entities",
                        "jvm",
                        "plugins_total",
                        "plugins_enabled",
                        "plugins_disabled",
                        "plugins",
                        "server"
                ),
                new ArrayList<>(root.keySet())
        );
        assertEquals("ok", root.get("status").getAsString());
        assertEquals(20d, root.getAsJsonObject("tps").get("1m").getAsDouble());
        assertEquals(12.25d, root.getAsJsonObject("mspt").get("avg").getAsDouble());
        assertEquals(3, root.getAsJsonObject("players").get("online").getAsInt());
        assertEquals(2, root.getAsJsonArray("worlds").size());
        assertEquals(150, root.get("total_loaded_chunks").getAsInt());
        assertEquals(70, root.get("total_entities").getAsInt());
        assertEquals(512L, root.getAsJsonObject("jvm").get("heap_used_bytes").getAsLong());
        assertTrue(json.indexOf("\"jvm\"") < json.indexOf("\"plugins_total\""));
        assertTrue(json.indexOf("\"plugins_total\"") < json.indexOf("\"plugins_enabled\""));
        assertTrue(json.indexOf("\"plugins_enabled\"") < json.indexOf("\"plugins_disabled\""));
        assertTrue(json.indexOf("\"plugins_disabled\"") < json.indexOf("\"plugins\":"));
        assertTrue(json.indexOf("\"plugins\":") < json.indexOf("\"server\":"));
        assertEquals("26.3", root.getAsJsonObject("server").get("api_version").getAsString());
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
                JvmMetrics.empty(),
                List.of(),
                null
        );
        String json = MetricsJson.toJson(snapshot);
        JsonObject tps = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("tps");
        assertEquals(0d, tps.get("1m").getAsDouble());
        assertEquals(0d, tps.get("5m").getAsDouble());
        assertEquals(0d, tps.get("15m").getAsDouble());
        assertFalse(json.contains("NaN"));
        assertTrue(json.contains("\"worlds\":[]"));
        assertTrue(json.contains("\"gc\":[]"));
        assertEquals(0, JsonParser.parseString(json).getAsJsonObject().get("plugins_total").getAsInt());
        assertEquals(0, JsonParser.parseString(json).getAsJsonObject().get("plugins_enabled").getAsInt());
        assertEquals(0, JsonParser.parseString(json).getAsJsonObject().get("plugins_disabled").getAsInt());
        assertTrue(json.contains("\"plugins\":[]"));
        JsonObject server = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("server");
        assertEquals("", server.get("software").getAsString());
        assertEquals("", server.get("server_version").getAsString());
        assertEquals("", server.get("mc_version").getAsString());
        assertEquals("", server.get("api_version").getAsString());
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
                ),
                List.of(
                        new MetricsSnapshot.PluginSample(
                                "Essentials", "2.21.0", true, "1.21", List.of("Vault"), "EssentialsX.jar", 1
                        ),
                        new MetricsSnapshot.PluginSample(
                                "a\"b\\c\n", "1\t2", false, " none ", List.of("a\"b", " "), "", -1
                        )
                ),
                new MetricsSnapshot.ServerInfo(
                        "Paper",
                        "26.3-273-main@a1b2c3d (2026-12-01T00:00:00Z)",
                        "1.21.11",
                        "26.3"
                )
        );
    }
}
