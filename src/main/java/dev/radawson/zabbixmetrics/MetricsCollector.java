package dev.radawson.zabbixmetrics;

import io.papermc.paper.ServerBuildInfo;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * Reads Bukkit and JVM state. {@link #capture()} must run on the server thread.
 * {@link #samplePlugins(Plugin[])} only reads the array it is given.
 * Plugin API compatibility is computed from that same sample.
 */
public final class MetricsCollector {
    private static final Comparator<MetricsSnapshot.PluginSample> PLUGIN_ORDER =
            Comparator.comparing(MetricsSnapshot.PluginSample::name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(MetricsSnapshot.PluginSample::name)
                    .thenComparing(MetricsSnapshot.PluginSample::version)
                    .thenComparing(plugin -> plugin.enabled() ? 1 : 0);

    private MetricsCollector() {
    }

    public static MetricsSnapshot capture() {
        return capture(true);
    }

    /**
     * @param includeDisabled when false, plugins that are not enabled are omitted.
     * The plugin uses that until the server has finished enabling plugins, so a
     * plugin that has not started yet is not reported as disabled.
     */
    static MetricsSnapshot capture(boolean includeDisabled) {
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
        String serverVersion = Bukkit.getVersion();
        String minecraftVersion = Bukkit.getMinecraftVersion();
        MetricsSnapshot.ServerInfo server = readServer(minecraftVersion);
        return new MetricsSnapshot(
                "ok",
                System.currentTimeMillis(),
                serverVersion,
                minecraftVersion,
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
                JvmMetrics.capture(),
                samplePlugins(loadedPlugins(), includeDisabled, server.apiVersion()),
                server
        );
    }

    /**
     * Sorts plugins by name, case-insensitively, then by the original name, version, and enabled flag.
     * API version, dependencies, file name, and compatibility do not change that order.
     * A null array, a null entry, a null {@link PluginMeta}, or a null or blank version is safe.
     * When {@code includeDisabled} is false, plugins that are not enabled are left out.
     * {@code serverApiVersion} is a server API version or a raw {@code Bukkit.getBukkitVersion()} string.
     */
    static List<MetricsSnapshot.PluginSample> samplePlugins(Plugin[] loaded) {
        return samplePlugins(loaded, true, "");
    }

    static List<MetricsSnapshot.PluginSample> samplePlugins(Plugin[] loaded, boolean includeDisabled) {
        return samplePlugins(loaded, includeDisabled, "");
    }

    static List<MetricsSnapshot.PluginSample> samplePlugins(
            Plugin[] loaded,
            boolean includeDisabled,
            String serverApiVersion
    ) {
        if (loaded == null || loaded.length == 0) {
            return List.of();
        }
        String serverApi = ApiVersions.serverApi(serverApiVersion);
        List<MetricsSnapshot.PluginSample> samples = new ArrayList<>(loaded.length);
        for (Plugin plugin : loaded) {
            if (plugin == null) {
                continue;
            }
            MetricsSnapshot.PluginSample sample = readPlugin(plugin, serverApi);
            if (!includeDisabled && !sample.enabled()) {
                continue;
            }
            samples.add(sample);
        }
        samples.sort(PLUGIN_ORDER);
        return List.copyOf(samples);
    }

    private static MetricsSnapshot.ServerInfo readServer(String minecraftVersion) {
        String build = readBuild();
        if (build.isEmpty()) {
            build = readText(Bukkit::getVersion);
        }
        return new MetricsSnapshot.ServerInfo(
                readText(Bukkit::getName),
                build,
                minecraftVersion,
                ApiVersions.serverApi(readText(Bukkit::getBukkitVersion))
        );
    }

    private static String readBuild() {
        try {
            String value = ServerBuildInfo.buildInfo()
                    .asString(ServerBuildInfo.StringRepresentation.VERSION_FULL);
            if (value == null || value.isBlank()) {
                return "";
            }
            return value;
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String readText(Supplier<String> source) {
        try {
            String value = source.get();
            return value == null ? "" : value;
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static Plugin[] loadedPlugins() {
        PluginManager manager = Bukkit.getPluginManager();
        if (manager == null) {
            return null;
        }
        return manager.getPlugins();
    }

    private static MetricsSnapshot.PluginSample readPlugin(Plugin plugin, String serverApi) {
        String name = "";
        try {
            String reported = plugin.getName();
            if (reported != null) {
                name = reported;
            }
        } catch (RuntimeException ignored) {
            name = "";
        }
        boolean enabled = false;
        try {
            enabled = plugin.isEnabled();
        } catch (RuntimeException ignored) {
            enabled = false;
        }
        PluginMeta meta = pluginMeta(plugin);
        String apiVersion = pluginApiVersion(meta);
        return new MetricsSnapshot.PluginSample(
                name,
                pluginVersion(meta),
                enabled,
                apiVersion,
                pluginDepends(meta),
                PluginFiles.jarName(plugin),
                ApiVersions.compatible(apiVersion, serverApi)
        );
    }

    private static PluginMeta pluginMeta(Plugin plugin) {
        try {
            return plugin.getPluginMeta();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String pluginVersion(PluginMeta meta) {
        if (meta == null) {
            return "";
        }
        try {
            return meta.getVersion();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String pluginApiVersion(PluginMeta meta) {
        if (meta == null) {
            return "";
        }
        try {
            return ApiVersions.declared(meta.getAPIVersion());
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static List<String> pluginDepends(PluginMeta meta) {
        if (meta == null) {
            return List.of();
        }
        try {
            List<String> names = meta.getPluginDependencies();
            if (names == null || names.isEmpty()) {
                return List.of();
            }
            ArrayList<String> copy = new ArrayList<>(names.size());
            for (String name : names) {
                if (name != null && !name.isBlank()) {
                    copy.add(name);
                }
            }
            return List.copyOf(copy);
        } catch (RuntimeException ignored) {
            return List.of();
        }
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
