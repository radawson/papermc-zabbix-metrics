package dev.radawson.zabbixmetrics;

import java.util.List;

/**
 * Immutable metrics sample. HTTP threads only read a published instance;
 * they never call Bukkit.
 */
public record MetricsSnapshot(
        String status,
        long timestampEpochMs,
        String serverVersion,
        String minecraftVersion,
        long uptimeSeconds,
        Tps tps,
        Mspt mspt,
        Players players,
        List<WorldSample> worlds,
        int totalLoadedChunks,
        int totalEntities,
        JvmMetrics jvm,
        List<PluginSample> plugins
) {
    public MetricsSnapshot {
        status = status == null ? "ok" : status;
        serverVersion = serverVersion == null ? "" : serverVersion;
        minecraftVersion = minecraftVersion == null ? "" : minecraftVersion;
        tps = tps == null ? new Tps(0d, 0d, 0d) : tps;
        mspt = mspt == null ? new Mspt(0d, 0d) : mspt;
        players = players == null ? new Players(0, 0) : players;
        worlds = worlds == null ? List.of() : List.copyOf(worlds);
        jvm = jvm == null ? JvmMetrics.empty() : jvm;
        plugins = plugins == null ? List.of() : List.copyOf(plugins);
    }

    public int pluginsTotal() {
        return plugins.size();
    }

    public int pluginsEnabled() {
        int enabled = 0;
        for (PluginSample plugin : plugins) {
            if (plugin.enabled()) {
                enabled++;
            }
        }
        return enabled;
    }

    public int pluginsDisabled() {
        return pluginsTotal() - pluginsEnabled();
    }

    public record Tps(double oneMinute, double fiveMinutes, double fifteenMinutes) {
    }

    public record Mspt(double avg, double p95) {
    }

    public record Players(int online, int max) {
    }

    public record WorldSample(String name, int loadedChunks, int entities, int players) {
        public WorldSample {
            name = name == null ? "" : name;
        }
    }

    public record PluginSample(String name, String version, boolean enabled) {
        public PluginSample {
            name = name == null ? "" : name;
            if (version == null || version.isBlank()) {
                version = "";
            }
        }
    }
}
