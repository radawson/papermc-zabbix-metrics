package dev.radawson.zabbixmetrics;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.util.logging.Level;

public final class PaperMetricsPlugin extends JavaPlugin implements Listener {
    private volatile MetricsSnapshot snapshot;
    private volatile boolean pluginsSettled;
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
        pluginsSettled = false;
        try {
            snapshot = MetricsCollector.capture(false);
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
        getServer().getPluginManager().registerEvents(this, this);
        long ticks = config.intervalTicks();
        task = getServer().getScheduler().runTaskTimer(this, this::sample, ticks, ticks);
        getServer().getScheduler().runTask(this, this::settlePlugins);
        getLogger().info("Metrics endpoint listening on http://"
                + httpServer.bindAddress().getHostAddress() + ":" + httpServer.port() + "/metrics");
    }

    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        settlePlugins();
    }

    private void settlePlugins() {
        if (pluginsSettled) {
            return;
        }
        if (capture(true)) {
            pluginsSettled = true;
        }
    }

    private void sample() {
        if (!pluginsSettled) {
            settlePlugins();
            return;
        }
        capture(true);
    }

    private boolean capture(boolean includeDisabled) {
        try {
            snapshot = MetricsCollector.capture(includeDisabled);
            return true;
        } catch (Throwable throwable) {
            getLogger().log(Level.WARNING, "Metrics sample failed; keeping the previous snapshot", throwable);
            return false;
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
