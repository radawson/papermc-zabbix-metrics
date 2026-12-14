package dev.radawson.zabbixmetrics;

import java.util.ArrayList;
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
        List<PluginSample> plugins,
        ServerInfo server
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
        server = server == null ? ServerInfo.empty() : server;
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

    public record ServerInfo(String software, String serverVersion, String mcVersion, String apiVersion) {
        public ServerInfo {
            software = software == null ? "" : software;
            serverVersion = serverVersion == null ? "" : serverVersion;
            mcVersion = mcVersion == null ? "" : mcVersion;
            apiVersion = apiVersion == null ? "" : apiVersion;
        }

        public static ServerInfo empty() {
            return new ServerInfo("", "", "", "");
        }
    }

    public record PluginSample(
            String name,
            String version,
            boolean enabled,
            String apiVersion,
            List<String> depends,
            String file,
            int compatible
    ) {
        public PluginSample(String name, String version, boolean enabled) {
            this(name, version, enabled, "", List.of(), "", -1);
        }

        public PluginSample {
            name = name == null ? "" : name;
            if (version == null || version.isBlank()) {
                version = "";
            }
            apiVersion = ApiVersions.declared(apiVersion);
            depends = copyDepends(depends);
            if (file == null || file.isBlank()) {
                file = "";
            }
        }

        private static List<String> copyDepends(List<String> depends) {
            if (depends == null || depends.isEmpty()) {
                return List.of();
            }
            ArrayList<String> names = new ArrayList<>(depends.size());
            for (String dependency : depends) {
                if (dependency != null && !dependency.isBlank()) {
                    names.add(dependency);
                }
            }
            return List.copyOf(names);
        }
    }
}
