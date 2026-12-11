package dev.radawson.zabbixmetrics;

import org.bukkit.Bukkit;
import org.bukkit.World;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Reads Bukkit and JVM state. Call only from the server thread.
 */
public final class MetricsCollector {
    private MetricsCollector() {
    }

    public static MetricsSnapshot capture() {
        double[] tps = tps(Bukkit.getTPS());
        MsptCalculator.Result mspt = MsptCalculator.compute(Bukkit.getTickTimes());
        List<MetricsSnapshot.WorldSample> worlds = new ArrayList<>();
        int totalChunks = 0;
        int totalEntities = 0;
        for (World world : Bukkit.getWorlds()) {
            int chunks = Math.max(0, world.getChunkCount());
            int entities = Math.max(0, world.getEntityCount());
            int players = Math.max(0, world.getPlayerCount());
            totalChunks += chunks;
            totalEntities += entities;
            worlds.add(new MetricsSnapshot.WorldSample(world.getName(), chunks, entities, players));
        }
        worlds.sort(Comparator.comparing(MetricsSnapshot.WorldSample::name));
        int online = Bukkit.getOnlinePlayers() == null ? 0 : Math.max(0, Bukkit.getOnlinePlayers().size());
        return new MetricsSnapshot(
                "ok",
                System.currentTimeMillis(),
                Bukkit.getVersion(),
                Bukkit.getMinecraftVersion(),
                Math.max(0L, ManagementFactory.getRuntimeMXBean().getUptime() / 1000L),
                new MetricsSnapshot.Tps(
                        Numbers.round(tps[0], 2),
                        Numbers.round(tps[1], 2),
                        Numbers.round(tps[2], 2)
                ),
                new MetricsSnapshot.Mspt(mspt.avgMillis(), mspt.p95Millis()),
                new MetricsSnapshot.Players(online, Math.max(0, Bukkit.getMaxPlayers())),
                worlds,
                totalChunks,
                totalEntities,
                JvmMetrics.capture()
        );
    }

    private static double[] tps(double[] raw) {
        double[] values = new double[] {0d, 0d, 0d};
        if (raw == null) {
            return values;
        }
        for (int i = 0; i < Math.min(values.length, raw.length); i++) {
            values[i] = Numbers.finite(raw[i]);
        }
        return values;
    }
}
