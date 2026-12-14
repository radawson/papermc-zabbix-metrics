package dev.radawson.zabbixmetrics;

import java.util.Locale;

public final class MetricsJson {
    private MetricsJson() {
    }

    public static String toJson(MetricsSnapshot snapshot) {
        StringBuilder json = new StringBuilder(1024);
        json.append('{');
        stringField(json, "status", snapshot.status(), true);
        longField(json, "timestamp_epoch_ms", snapshot.timestampEpochMs());
        stringField(json, "server_version", snapshot.serverVersion(), false);
        stringField(json, "minecraft_version", snapshot.minecraftVersion(), false);
        longField(json, "uptime_seconds", snapshot.uptimeSeconds());
        json.append(",\"tps\":{");
        doubleField(json, "1m", snapshot.tps().oneMinute(), true);
        doubleField(json, "5m", snapshot.tps().fiveMinutes(), false);
        doubleField(json, "15m", snapshot.tps().fifteenMinutes(), false);
        json.append('}');
        json.append(",\"mspt\":{");
        doubleField(json, "avg", snapshot.mspt().avg(), true);
        doubleField(json, "p95", snapshot.mspt().p95(), false);
        json.append('}');
        json.append(",\"players\":{");
        intField(json, "online", snapshot.players().online(), true);
        intField(json, "max", snapshot.players().max(), false);
        json.append('}');
        json.append(",\"worlds\":[");
        boolean firstWorld = true;
        for (MetricsSnapshot.WorldSample world : snapshot.worlds()) {
            if (!firstWorld) {
                json.append(',');
            }
            firstWorld = false;
            json.append('{');
            stringField(json, "name", world.name(), true);
            intField(json, "loaded_chunks", world.loadedChunks(), false);
            intField(json, "entities", world.entities(), false);
            intField(json, "players", world.players(), false);
            json.append('}');
        }
        json.append(']');
        intField(json, "total_loaded_chunks", snapshot.totalLoadedChunks(), false);
        intField(json, "total_entities", snapshot.totalEntities(), false);
        JvmMetrics jvm = snapshot.jvm();
        json.append(",\"jvm\":{");
        longField(json, "heap_used_bytes", jvm.heapUsedBytes(), true);
        longField(json, "heap_committed_bytes", jvm.heapCommittedBytes(), false);
        longField(json, "heap_max_bytes", jvm.heapMaxBytes(), false);
        doubleField(json, "heap_used_pct", jvm.heapUsedPct(), false);
        longField(json, "non_heap_used_bytes", jvm.nonHeapUsedBytes(), false);
        longField(json, "gc_total_count", jvm.gcTotalCount(), false);
        longField(json, "gc_total_time_ms", jvm.gcTotalTimeMs(), false);
        json.append(",\"gc\":[");
        boolean firstGc = true;
        for (JvmMetrics.Gc collector : jvm.collectors()) {
            if (!firstGc) {
                json.append(',');
            }
            firstGc = false;
            json.append('{');
            stringField(json, "name", collector.name(), true);
            longField(json, "count", collector.count(), false);
            longField(json, "time_ms", collector.timeMs(), false);
            json.append('}');
        }
        json.append("]}");
        intField(json, "plugins_total", snapshot.pluginsTotal(), false);
        intField(json, "plugins_enabled", snapshot.pluginsEnabled(), false);
        intField(json, "plugins_disabled", snapshot.pluginsDisabled(), false);
        json.append(",\"plugins\":[");
        boolean firstPlugin = true;
        for (MetricsSnapshot.PluginSample plugin : snapshot.plugins()) {
            if (!firstPlugin) {
                json.append(',');
            }
            firstPlugin = false;
            json.append('{');
            stringField(json, "name", plugin.name(), true);
            stringField(json, "version", plugin.version(), false);
            boolField(json, "enabled", plugin.enabled(), false);
            stringField(json, "api_version", plugin.apiVersion(), false);
            json.append(",\"depends\":[");
            boolean firstDependency = true;
            for (String dependency : plugin.depends()) {
                if (!firstDependency) {
                    json.append(',');
                }
                firstDependency = false;
                json.append(quote(dependency));
            }
            json.append(']');
            stringField(json, "file", plugin.file(), false);
            intField(json, "compatible", plugin.compatible(), false);
            json.append('}');
        }
        json.append(']');
        MetricsSnapshot.ServerInfo server = snapshot.server();
        json.append(",\"server\":{");
        stringField(json, "software", server.software(), true);
        stringField(json, "server_version", server.serverVersion(), false);
        stringField(json, "mc_version", server.mcVersion(), false);
        stringField(json, "api_version", server.apiVersion(), false);
        json.append('}');
        json.append('}');
        return json.toString();
    }

    static String quote(String value) {
        if (value == null) {
            return "\"\"";
        }
        StringBuilder quoted = new StringBuilder(value.length() + 2);
        quoted.append('"');
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            switch (current) {
                case '"' -> quoted.append("\\\"");
                case '\\' -> quoted.append("\\\\");
                case '\b' -> quoted.append("\\b");
                case '\f' -> quoted.append("\\f");
                case '\n' -> quoted.append("\\n");
                case '\r' -> quoted.append("\\r");
                case '\t' -> quoted.append("\\t");
                default -> {
                    if (current < 0x20) {
                        quoted.append(String.format(Locale.ROOT, "\\u%04x", (int) current));
                    } else {
                        quoted.append(current);
                    }
                }
            }
        }
        quoted.append('"');
        return quoted.toString();
    }

    static String decimal(double value) {
        if (!Double.isFinite(value)) {
            return "0";
        }
        String rendered = String.format(Locale.ROOT, "%.4f", value);
        int end = rendered.length();
        while (end > 0 && rendered.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && rendered.charAt(end - 1) == '.') {
            end--;
        }
        rendered = rendered.substring(0, end);
        if (rendered.isEmpty() || "-".equals(rendered) || "-0".equals(rendered)) {
            return "0";
        }
        return rendered;
    }

    private static void stringField(StringBuilder json, String key, String value, boolean first) {
        comma(json, first);
        json.append(quote(key)).append(':').append(quote(value));
    }

    private static void longField(StringBuilder json, String key, long value, boolean first) {
        comma(json, first);
        json.append(quote(key)).append(':').append(value);
    }

    private static void longField(StringBuilder json, String key, long value) {
        longField(json, key, value, false);
    }

    private static void intField(StringBuilder json, String key, int value, boolean first) {
        comma(json, first);
        json.append(quote(key)).append(':').append(value);
    }

    private static void doubleField(StringBuilder json, String key, double value, boolean first) {
        comma(json, first);
        json.append(quote(key)).append(':').append(decimal(value));
    }

    private static void boolField(StringBuilder json, String key, boolean value, boolean first) {
        comma(json, first);
        json.append(quote(key)).append(':').append(value ? "true" : "false");
    }

    private static void comma(StringBuilder json, boolean first) {
        if (!first) {
            json.append(',');
        }
    }
}
