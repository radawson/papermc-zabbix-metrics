package dev.radawson.zabbixmetrics;

import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.util.logging.Level;

public final class PaperMetricsPlugin extends JavaPlugin {
    private volatile MetricsSnapshot snapshot;
    private BukkitTask task;
    private MetricsHttpServer httpServer;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        PluginConfig config;
        try {
            config = PluginConfig.parse(
                    getConfig().getString("bind-address", PluginConfig.DEFAULT_BIND),
                    getConfig().getInt("port", PluginConfig.DEFAULT_PORT),
                    getConfig().getInt("sample-interval-seconds", PluginConfig.DEFAULT_INTERVAL_SECONDS)
            );
        } catch (IllegalArgumentException exception) {
            getLogger().severe(exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (!config.loopback()) {
            getLogger().warning("Metrics bind address " + config.bindAddress().getHostAddress()
                    + " is not loopback. The endpoint has no authentication.");
        }
        try {
            snapshot = MetricsCollector.capture();
        } catch (Throwable throwable) {
            getLogger().log(Level.WARNING, "Initial metrics sample failed", throwable);
        }
        try {
            httpServer = MetricsHttpServer.start(config.bindAddress(), config.port(), () -> snapshot);
        } catch (IOException exception) {
            getLogger().severe("Could not start metrics endpoint on "
                    + config.bindAddress().getHostAddress() + ":" + config.port() + ": " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        long ticks = config.intervalTicks();
        task = getServer().getScheduler().runTaskTimer(this, this::sample, ticks, ticks);
        getLogger().info("Metrics endpoint listening on http://"
                + httpServer.bindAddress().getHostAddress() + ":" + httpServer.port() + "/metrics");
    }

    private void sample() {
        try {
            snapshot = MetricsCollector.capture();
        } catch (Throwable throwable) {
            getLogger().log(Level.WARNING, "Metrics sample failed; keeping the previous snapshot", throwable);
        }
    }

    @Override
    public void onDisable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (httpServer != null) {
            httpServer.close();
            httpServer = null;
        }
    }
}
