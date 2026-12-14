package dev.radawson.zabbixmetrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginInventoryTest {
    private static final Object THROW = new Object();
    private static final Object THROW_VERSION = new Object();
    private static final Object THROW_API = new Object();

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
        assertEquals("", serialized.get(0).getAsJsonObject().get("api_version").getAsString());
        assertEquals(0, serialized.get(0).getAsJsonObject().getAsJsonArray("depends").size());
        assertEquals("", serialized.get(0).getAsJsonObject().get("file").getAsString());
        assertEquals(-1, serialized.get(0).getAsJsonObject().get("compatible").getAsInt());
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
        assertEquals("", plugins.get(0).apiVersion());
        assertTrue(plugins.get(0).depends().isEmpty());
        assertEquals("", plugins.get(0).file());
        assertEquals(-1, plugins.get(0).compatible());
        assertEquals(0, snapshot(plugins).pluginsEnabled());
        assertEquals(1, snapshot(plugins).pluginsDisabled());
    }

    @Test
    void readsApiCompatibilityDependenciesAndJarName() throws Exception {
        try (URLClassLoader named = new URLClassLoader("Vault.jar", new URL[0], Plugin.class.getClassLoader());
             URLClassLoader singleUrl = new URLClassLoader(
                     "app",
                     new URL[] {URI.create("file:///opt/plugins/LuckPerms.jar").toURL()},
                     Plugin.class.getClassLoader()
             );
             URLClassLoader pathName = new URLClassLoader(
                     "plugins/EssentialsX.jar",
                     new URL[0],
                     Plugin.class.getClassLoader()
             )) {
            Plugin[] loaded = new Plugin[] {
                    plugin(named, "Vault", "1.7.3", false, "none", List.of()),
                    plugin(singleUrl, "LuckPerms", "5.4", true, "1.21", List.of("Vault")),
                    plugin(pathName, "Future", "9", true, "26.4", Arrays.asList("Vault", " ", null)),
                    plugin("Old", "1", true, "1.13", List.of()),
                    plugin("Same", "1", true, " 26.3 ", List.of("a\"b")),
                    plugin("Patch", "1", true, "1.21.1", List.of()),
                    plugin("BrokenApi", "1", true, THROW_API, List.of())
            };
            List<MetricsSnapshot.PluginSample> plugins = MetricsCollector.samplePlugins(
                    loaded,
                    true,
                    "26.3.build.273-stable"
            );

            MetricsSnapshot.PluginSample vault = named(plugins, "Vault");
            assertEquals("", vault.apiVersion());
            assertEquals(-1, vault.compatible());
            assertEquals("Vault.jar", vault.file());
            assertTrue(vault.depends().isEmpty());

            MetricsSnapshot.PluginSample luck = named(plugins, "LuckPerms");
            assertEquals("1.21", luck.apiVersion());
            assertEquals(1, luck.compatible());
            assertEquals(List.of("Vault"), luck.depends());
            assertEquals("LuckPerms.jar", luck.file());

            MetricsSnapshot.PluginSample future = named(plugins, "Future");
            assertEquals("26.4", future.apiVersion());
            assertEquals(0, future.compatible());
            assertEquals(List.of("Vault"), future.depends());
            assertEquals("", future.file());

            assertEquals(1, named(plugins, "Old").compatible());
            assertEquals("26.3", named(plugins, "Same").apiVersion());
            assertEquals(1, named(plugins, "Same").compatible());
            assertEquals(List.of("a\"b"), named(plugins, "Same").depends());

            List<MetricsSnapshot.PluginSample> against121 = MetricsCollector.samplePlugins(
                    new Plugin[] {plugin("Patch", "1", true, "1.21.1", List.of()), plugin("Line", "1", true, "1.21", List.of())},
                    true,
                    "1.21"
            );
            assertEquals(0, named(against121, "Patch").compatible());
            assertEquals(1, named(against121, "Line").compatible());

            MetricsSnapshot.PluginSample broken = named(plugins, "BrokenApi");
            assertEquals("1", broken.version());
            assertEquals("", broken.apiVersion());
            assertTrue(broken.depends().isEmpty());
            assertEquals(-1, broken.compatible());

            String json = MetricsJson.toJson(snapshot(plugins));
            assertTrue(json.contains("\"depends\":[\"a\\\"b\"]"));
            assertTrue(json.contains("\"compatible\":0"));
            assertTrue(json.contains("\"compatible\":1"));
            assertTrue(json.contains("\"compatible\":-1"));
        }
    }

    @Test
    void compatibilityFieldsDoNotChangeSortOrder() {
        Plugin[] loaded = new Plugin[] {
                plugin("Same", "1", true, "26.4", List.of("Zeta")),
                plugin("Same", "1", true, "1.13", List.of("Alpha"))
        };
        List<MetricsSnapshot.PluginSample> plugins = MetricsCollector.samplePlugins(loaded, true, "26.3");
        assertEquals(List.of("26.4", "1.13"), plugins.stream().map(MetricsSnapshot.PluginSample::apiVersion).toList());
        assertEquals(List.of(List.of("Zeta"), List.of("Alpha")), plugins.stream().map(MetricsSnapshot.PluginSample::depends).toList());
        assertEquals(List.of(0, 1), plugins.stream().map(MetricsSnapshot.PluginSample::compatible).toList());
    }

    @Test
    void jarLocationsYieldOnlyTheFileName() throws Exception {
        assertEquals("Vault.jar", PluginFiles.nameFromLocation(URI.create("jar:file:///tmp/Vault.jar!/plugin.yml").toURL()));
        assertEquals("My Plugin.jar", PluginFiles.nameFromLocation(URI.create("file:///tmp/My%20Plugin.jar").toURL()));
        assertEquals("", PluginFiles.plainJarName("../Vault.jar"));
        assertEquals("", PluginFiles.plainJarName("plugins\\Vault.jar"));
        assertEquals("", PluginFiles.plainJarName("Vault.zip"));
        assertEquals("Vault.JAR", PluginFiles.plainJarName("Vault.JAR"));
    }

    private static Plugin plugin(String name, Object version, boolean enabled) {
        return plugin(name, version, enabled, false);
    }

    private static Plugin plugin(String name, String version, boolean enabled, Object api, List<String> depends) {
        return plugin(Plugin.class.getClassLoader(), name, version, enabled, api, depends);
    }

    private static Plugin plugin(
            ClassLoader loader,
            String name,
            String version,
            boolean enabled,
            Object api,
            List<String> depends
    ) {
        Object described = api == THROW_API ? throwingApi(version) : meta(version, api instanceof String text ? text : null, depends);
        return proxy(loader, name, false, enabled, described);
    }

    private static Plugin plugin(String name, Object version, boolean enabled, boolean nullMeta) {
        Object meta = nullMeta ? null : version instanceof String text ? meta(text) : version;
        return proxy(name, false, enabled, meta);
    }

    private static Plugin namedThrow(String name, String version, boolean enabled) {
        return proxy(name, true, enabled, meta(version));
    }

    private static Plugin proxy(String name, boolean throwName, boolean enabled, Object meta) {
        return proxy(Plugin.class.getClassLoader(), name, throwName, enabled, meta);
    }

    private static Plugin proxy(ClassLoader loader, String name, boolean throwName, boolean enabled, Object meta) {
        return (Plugin) Proxy.newProxyInstance(
                loader,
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

    private static PluginMeta throwingApi(String version) {
        return (PluginMeta) Proxy.newProxyInstance(
                PluginMeta.class.getClassLoader(),
                new Class<?>[] {PluginMeta.class},
                (proxy, method, args) -> {
                    if ("getVersion".equals(method.getName())) {
                        return version;
                    }
                    if ("getAPIVersion".equals(method.getName()) || "getPluginDependencies".equals(method.getName())) {
                        throw new IllegalStateException("api");
                    }
                    if ("hashCode".equals(method.getName())) {
                        return System.identityHashCode(proxy);
                    }
                    return defaultReturn(method.getReturnType());
                }
        );
    }

    private static PluginMeta meta(String version) {
        return meta(version, null, null);
    }

    private static PluginMeta meta(String version, String apiVersion, List<String> depends) {
        return (PluginMeta) Proxy.newProxyInstance(
                PluginMeta.class.getClassLoader(),
                new Class<?>[] {PluginMeta.class},
                (proxy, method, args) -> {
                    if ("getVersion".equals(method.getName())) {
                        return version;
                    }
                    if ("getAPIVersion".equals(method.getName())) {
                        return apiVersion;
                    }
                    if ("getPluginDependencies".equals(method.getName())) {
                        return depends;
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

    private static MetricsSnapshot.PluginSample named(List<MetricsSnapshot.PluginSample> plugins, String name) {
        for (MetricsSnapshot.PluginSample plugin : plugins) {
            if (name.equals(plugin.name())) {
                return plugin;
            }
        }
        throw new AssertionError(name);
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
                plugins,
                new MetricsSnapshot.ServerInfo("Paper", "26.3-273-main@abc (2026-01-01T00:00:00Z)", "mc", "26.3")
        );
    }
}
