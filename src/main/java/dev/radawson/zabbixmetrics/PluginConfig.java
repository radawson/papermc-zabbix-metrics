package dev.radawson.zabbixmetrics;

import java.net.InetAddress;
import java.net.UnknownHostException;

public record PluginConfig(InetAddress bindAddress, int port, int sampleIntervalSeconds) {
    public static final String DEFAULT_BIND = "127.0.0.1";
    public static final int DEFAULT_PORT = 9150;
    public static final int DEFAULT_INTERVAL_SECONDS = 5;

    public static PluginConfig parse(String bindAddress, int port, int sampleIntervalSeconds) {
        String bind = bindAddress == null || bindAddress.isBlank() ? DEFAULT_BIND : bindAddress.trim();
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("port must be between 1 and 65535");
        }
        if (sampleIntervalSeconds < 1 || sampleIntervalSeconds > 3600) {
            throw new IllegalArgumentException("sample-interval-seconds must be between 1 and 3600");
        }
        try {
            return new PluginConfig(InetAddress.getByName(bind), port, sampleIntervalSeconds);
        } catch (UnknownHostException exception) {
            throw new IllegalArgumentException("bind-address is not a valid address: " + bind, exception);
        }
    }

    public long intervalTicks() {
        return sampleIntervalSeconds * 20L;
    }

    public boolean loopback() {
        return bindAddress.isLoopbackAddress();
    }
}
