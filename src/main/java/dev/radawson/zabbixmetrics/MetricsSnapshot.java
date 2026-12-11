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
        JvmMetrics jvm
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
}
