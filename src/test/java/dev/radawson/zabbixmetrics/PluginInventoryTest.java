package dev.radawson.zabbixmetrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginInventoryTest {
    private static final Object THROW = new Object();
    private static final Object THROW_VERSION = new Object();

    @Test
    void samplesPluginsInCaseInsensitiveOrderAndCountsStates() {
        List<MetricsSnapshot.PluginSample> plugins = MetricsCollector.samplePlugins(new Plugin[] {
                plugin("zeta", "1", false),
                plugin("Alpha", null, true),
                plugin("bravo", " \t", true),
                plugin("Spark", "b", true),
                plugin("spark", "a", false),
                plugin("ViaVersion", "2.0", true),
                plugin("ViaVersion", "1.0", false),
                null
        });

        assertEquals(
                List.of("Alpha", "bravo", "Spark", "spark", "ViaVersion", "ViaVersion", "zeta"),
                plugins.stream().map(MetricsSnapshot.PluginSample::name).toList()
        );
        assertEquals(List.of("", "", "b", "a", "1.0", "2.0", "1"), plugins.stream().map(MetricsSnapshot.PluginSample::version).toList());
        assertEquals(7, plugins.size());
        MetricsSnapshot snapshot = snapshot(plugins);
        assertEquals(7, snapshot.pluginsTotal());
        assertEquals(4, snapshot.pluginsEnabled());
        assertEquals(3, snapshot.pluginsDisabled());

        JsonObject root = JsonParser.parseString(MetricsJson.toJson(snapshot)).getAsJsonObject();
        assertEquals(7, root.get("plugins_total").getAsInt());
        assertEquals(4, root.get("plugins_enabled").getAsInt());
        assertEquals(3, root.get("plugins_disabled").getAsInt());
        JsonArray serialized = root.getAsJsonArray("plugins");
        assertEquals("Alpha", serialized.get(0).getAsJsonObject().get("name").getAsString());
        assertEquals("", serialized.get(0).getAsJsonObject().get("version").getAsString());
        assertTrue(serialized.get(0).getAsJsonObject().get("enabled").getAsBoolean());
        assertEquals("ViaVersion", serialized.get(4).getAsJsonObject().get("name").getAsString());
        assertEquals("1.0", serialized.get(4).getAsJsonObject().get("version").getAsString());
        assertFalse(serialized.get(4).getAsJsonObject().get("enabled").getAsBoolean());
        assertEquals("zeta", serialized.get(6).getAsJsonObject().get("name").getAsString());
        assertEquals(20d, root.getAsJsonObject("tps").get("1m").getAsDouble());
        assertEquals("world", root.getAsJsonArray("worlds").get(0).getAsJsonObject().get("name").getAsString());
    }

    @Test
    void versionFallsBackWhenMetaIsMissingOrUnreadable() {
        List<MetricsSnapshot.PluginSample> plugins = MetricsCollector.samplePlugins(new Plugin[] {
                plugin("NullMeta", null, true, true),
                plugin("NullVersion", null, false),
                plugin("BlankVersion", "   ", true),
                plugin("ThrownMeta", THROW, true),
                plugin("ThrownVersion", THROW_VERSION, false),
                plugin("Kept", "1.2.3", true),
                namedThrow("BrokenName", "9", true)
        });

        assertEquals(List.of("", "BlankVersion", "Kept", "NullMeta", "NullVersion", "ThrownMeta", "ThrownVersion"),
                plugins.stream().map(MetricsSnapshot.PluginSample::name).toList());
        assertEquals(List.of("9", "", "1.2.3", "", "", "", ""),
                plugins.stream().map(MetricsSnapshot.PluginSample::version).toList());
        MetricsSnapshot snapshot = snapshot(plugins);
        assertEquals(7, snapshot.pluginsTotal());
        assertEquals(5, snapshot.pluginsEnabled());
        assertEquals(2, snapshot.pluginsDisabled());
    }

    @Test
    void startupSampleOmitsPluginsThatAreNotEnabledYet() {
        Plugin[] loaded = new Plugin[] {
                plugin("Later", "1.0", false),
                plugin("Ready", "2.0", true),
                null
        };
        List<MetricsSnapshot.PluginSample> settled = MetricsCollector.samplePlugins(loaded);
        List<MetricsSnapshot.PluginSample> starting = MetricsCollector.samplePlugins(loaded, false);

        assertEquals(List.of("Later", "Ready"), settled.stream().map(MetricsSnapshot.PluginSample::name).toList());
        assertFalse(settled.get(0).enabled());
        assertEquals(List.of("Ready"), starting.stream().map(MetricsSnapshot.PluginSample::name).toList());
        assertTrue(starting.get(0).enabled());
        assertEquals(1, snapshot(starting).pluginsTotal());
        assertEquals(1, snapshot(starting).pluginsEnabled());
        assertEquals(0, snapshot(starting).pluginsDisabled());
    }

    @Test
    void nullAndEmptyPluginArraysAreEmpty() {
        assertTrue(MetricsCollector.samplePlugins(null).isEmpty());
        assertTrue(MetricsCollector.samplePlugins(new Plugin[0]).isEmpty());
        MetricsSnapshot snapshot = snapshot(List.of());
        assertEquals(0, snapshot.pluginsTotal());
        assertEquals(0, snapshot.pluginsEnabled());
        assertEquals(0, snapshot.pluginsDisabled());
    }

    @Test
    void failedEnabledReadCountsAsDisabled() {
        Plugin plugin = (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[] {Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "Spark";
                    case "isEnabled" -> throw new IllegalStateException("enabled");
                    case "getPluginMeta" -> meta("1.0");
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "Spark";
                    default -> defaultReturn(method.getReturnType());
                }
        );
        List<MetricsSnapshot.PluginSample> plugins = MetricsCollector.samplePlugins(new Plugin[] {plugin});
        assertEquals(1, plugins.size());
        assertFalse(plugins.get(0).enabled());
        assertEquals("1.0", plugins.get(0).version());
        assertEquals(0, snapshot(plugins).pluginsEnabled());
        assertEquals(1, snapshot(plugins).pluginsDisabled());
    }

    private static Plugin plugin(String name, Object version, boolean enabled) {
        return plugin(name, version, enabled, false);
    }

    private static Plugin plugin(String name, Object version, boolean enabled, boolean nullMeta) {
        Object meta = nullMeta ? null : version instanceof String text ? meta(text) : version;
        return proxy(name, false, enabled, meta);
    }

    private static Plugin namedThrow(String name, String version, boolean enabled) {
        return proxy(name, true, enabled, meta(version));
    }

    private static Plugin proxy(String name, boolean throwName, boolean enabled, Object meta) {
        return (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[] {Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> {
                        if (throwName) {
                            throw new IllegalStateException("name");
                        }
                        yield name;
                    }
                    case "isEnabled" -> enabled;
                    case "getPluginMeta" -> {
                        if (meta == THROW) {
                            throw new IllegalStateException("meta");
                        }
                        if (meta == THROW_VERSION) {
                            yield throwingVersion();
                        }
                        yield meta;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> String.valueOf(name);
                    default -> defaultReturn(method.getReturnType());
                }
        );
    }

    private static PluginMeta throwingVersion() {
        return (PluginMeta) Proxy.newProxyInstance(
                PluginMeta.class.getClassLoader(),
                new Class<?>[] {PluginMeta.class},
                (proxy, method, args) -> {
                    if ("getVersion".equals(method.getName())) {
                        throw new IllegalStateException("version");
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    return defaultReturn(method.getReturnType());
                }
        );
    }

    private static PluginMeta meta(String version) {
        return (PluginMeta) Proxy.newProxyInstance(
                PluginMeta.class.getClassLoader(),
                new Class<?>[] {PluginMeta.class},
                (proxy, method, args) -> {
                    if ("getVersion".equals(method.getName())) {
                        return version;
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(method.getName())) {
                        return proxy == args[0];
                    }
                    if ("toString".equals(method.getName())) {
                        return "meta";
                    }
                    return defaultReturn(method.getReturnType());
                }
        );
    }

    private static Object defaultReturn(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == double.class) {
            return 0d;
        }
        if (type == float.class) {
            return 0f;
        }
        return null;
    }

    private static MetricsSnapshot snapshot(List<MetricsSnapshot.PluginSample> plugins) {
        return new MetricsSnapshot(
                "ok",
                1L,
                "Paper",
                "mc",
                1L,
                new MetricsSnapshot.Tps(20d, 20d, 20d),
                new MetricsSnapshot.Mspt(1d, 1d),
                new MetricsSnapshot.Players(0, 20),
                List.of(new MetricsSnapshot.WorldSample("world", 1, 1, 0)),
                1,
                1,
                JvmMetrics.empty(),
                plugins
        );
    }
}
