package dev.radawson.zabbixmetrics;

import org.bukkit.plugin.Plugin;

import java.lang.reflect.Proxy;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.security.ProtectionDomain;

/**
 * Jar file name for a loaded plugin. The archive is not opened.
 *
 * <p>Paper names a plugin class loader with the jar file name and gives it that
 * jar as its single URL. A path, a classpath of more than one URL, or the
 * application class loader is ignored.
 */
final class PluginFiles {
    private PluginFiles() {
    }

    static String jarName(Plugin plugin) {
        if (plugin == null) {
            return "";
        }
        try {
            return jarName(plugin.getClass());
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private static String jarName(Class<?> type) {
        ClassLoader loader = type.getClassLoader();
        if (!usable(loader)) {
            return "";
        }
        String named = plainJarName(loader.getName());
        if (!named.isEmpty()) {
            return named;
        }
        if (loader instanceof URLClassLoader urls) {
            URL[] entries = urls.getURLs();
            if (entries != null && entries.length == 1) {
                String fromUrl = plainJarName(nameFromLocation(entries[0]));
                if (!fromUrl.isEmpty()) {
                    return fromUrl;
                }
            }
        }
        if (Proxy.isProxyClass(type)) {
            return "";
        }
        ProtectionDomain domain = type.getProtectionDomain();
        if (domain == null || domain.getCodeSource() == null) {
            return "";
        }
        return plainJarName(nameFromLocation(domain.getCodeSource().getLocation()));
    }

    private static boolean usable(ClassLoader loader) {
        return loader != null
                && loader != ClassLoader.getSystemClassLoader()
                && loader != ClassLoader.getPlatformClassLoader();
    }

    static String nameFromLocation(URL location) {
        if (location == null) {
            return "";
        }
        try {
            if ("jar".equalsIgnoreCase(location.getProtocol())) {
                String spec = location.getPath();
                int bang = spec.indexOf('!');
                if (bang >= 0) {
                    spec = spec.substring(0, bang);
                }
                if (spec.isEmpty()) {
                    return "";
                }
                return nameFromLocation(URI.create(spec).toURL());
            }
            if (!"file".equalsIgnoreCase(location.getProtocol())) {
                return "";
            }
            Path file = Path.of(location.toURI()).getFileName();
            return file == null ? "" : file.toString();
        } catch (RuntimeException | URISyntaxException | java.io.IOException ignored) {
            return "";
        }
    }

    static String plainJarName(String name) {
        if (name == null) {
            return "";
        }
        String value = name.trim();
        if (value.length() < 5 || !value.regionMatches(true, value.length() - 4, ".jar", 0, 4)) {
            return "";
        }
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current < 0x20 || current == 0x7f || current == '/' || current == '\\') {
                return "";
            }
        }
        return value;
    }
}
