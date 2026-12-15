# papermc-zabbix-metrics

Localhost metrics for a Paper 26.3 server, plus a Zabbix 7.0 template that polls them with agent 2.

The plugin samples TPS, MSPT, players, worlds, loaded plugins, and the JVM on the main thread, stores an immutable snapshot, and serves that snapshot on `127.0.0.1:9150`. HTTP requests never call Bukkit and never run on the server thread.

## Requirements

- Paper `26.3` (API `26.3.build.273-stable`)
- Java 25 on the dedicated server
- Zabbix 7.0 server and `zabbix-agent2` on the host
- `curl` and Python 3 for the agent user parameters

## Build

```bash
./gradlew test build
```

The plugin jar is `build/libs/papermc-zabbix-metrics-1.2.0.jar`. It has no runtime dependencies beyond the JDK and Paper.

## Install the plugin

Copy the jar into the server `plugins/` directory and restart Paper. The first start writes `plugins/PaperMCZabbixMetrics/config.yml`.

```yaml
bind-address: 127.0.0.1
port: 9150
sample-interval-seconds: 5
```

`9150` stays clear of BlueMap (`8100`/`8200`) and Minecraft (`25565`). The default bind address is loopback. The endpoint has no authentication, so leave it on localhost.

Check it from the host:

```bash
curl -fsS http://127.0.0.1:9150/health
curl -fsS http://127.0.0.1:9150/metrics
```

`/health` returns `{"status":"ok"}`. `/metrics` returns the latest snapshot. `onDisable` stops the HTTP server with `stop(0)` and shuts down its daemon executor, so a Paper stop does not wait on the listener.

### Metrics JSON

```json
{
  "status": "ok",
  "timestamp_epoch_ms": 1700000000000,
  "server_version": "Paper 26.3",
  "minecraft_version": "1.21.11",
  "uptime_seconds": 3600,
  "tps": { "1m": 20.0, "5m": 19.95, "15m": 19.98 },
  "mspt": { "avg": 12.4, "p95": 28.1 },
  "players": { "online": 3, "max": 40 },
  "worlds": [
    { "name": "world", "loaded_chunks": 812, "entities": 240, "players": 3 }
  ],
  "total_loaded_chunks": 812,
  "total_entities": 240,
  "jvm": {
    "heap_used_bytes": 1073741824,
    "heap_committed_bytes": 2147483648,
    "heap_max_bytes": 4294967296,
    "heap_used_pct": 25.0,
    "non_heap_used_bytes": 123456789,
    "gc_total_count": 40,
    "gc_total_time_ms": 850,
    "gc": [{ "name": "G1 Young Generation", "count": 38, "time_ms": 700 }]
  },
  "plugins_total": 2,
  "plugins_enabled": 1,
  "plugins_disabled": 1,
  "plugins": [
    {
      "name": "Essentials",
      "version": "2.21.0",
      "enabled": true,
      "api_version": "1.21",
      "depends": ["Vault"],
      "file": "EssentialsX.jar",
      "compatible": 1
    },
    {
      "name": "Vault",
      "version": "1.7.3",
      "enabled": false,
      "api_version": "",
      "depends": [],
      "file": "Vault.jar",
      "compatible": -1
    }
  ],
  "server": {
    "software": "Paper",
    "server_version": "26.3-273-main@a1b2c3d (2026-12-01T00:00:00Z)",
    "mc_version": "1.21.11",
    "api_version": "26.3"
  }
}
```

MSPT uses `Bukkit.getTickTimes()`. Zero and negative slots (the unused part of Paper's sample) are dropped. `avg` is the mean of the remaining samples. `p95` is the nearest-rank percentile: sort the positive samples and take index `ceil(0.95 * n) - 1`. Both are milliseconds, rounded to 3 decimals. An empty sample is `0`.

Plugins come from `Bukkit.getPluginManager().getPlugins()` on that same main-thread sample. The array is sorted by name, case-insensitively, then by the original name, version, and enabled flag so the order does not depend on Bukkit's iteration order. API version, dependencies, file name, and compatibility do not change that order. Each entry has `name`, `version`, `enabled`, `api_version`, `depends`, `file`, and `compatible`. `version` is `plugin.getPluginMeta().getVersion()`. A null meta, a thrown meta lookup, or a null or blank version is stored as `""`. `enabled` is `plugin.isEnabled()`. `api_version` is `plugin.getPluginMeta().getAPIVersion()` from `plugin.yml` or `paper-plugin.yml`. Null, blank, or `none` is stored as `""`. `depends` is the hard dependency names from `getPluginDependencies()`, in declaration order. `file` is the jar file name when the plugin class loader is named with that name, or when the loader has a single jar URL. The archive is not opened. A path, the application class loader, or anything that is not a jar file name is stored as `""`. `compatible` is `1` when the declared `api_version` is no newer than the server API version, `0` when it is newer, and `-1` when none is declared or the value is not numeric. Comparison is numeric per component, and a missing component is `0`, so `1.21` and `1.21.0` are equal. `1.13`, `1.21`, and `26.3` compare as numbers, so `1.21` is older than `26.3`. Until `ServerLoadEvent`, plugins that are not enabled are left out of the list, and the snapshot is taken again when that event fires (and on the next server tick if the plugin is enabled after startup). A restart therefore does not report plugins that have not started yet as disabled. `plugins_total` is the length of `plugins`. `plugins_enabled` and `plugins_disabled` split that list. Names, versions, dependency names, and file names are JSON-escaped. Existing `/metrics` fields are unchanged; the plugin fields are added after `jvm`, and `server` is added after `plugins`. `/health` is still `{"status":"ok"}`.

`server` is collected on that same main-thread sample. `software` is `Bukkit.getName()` (for example `Paper`). `server_version` is the full build string from `ServerBuildInfo` (`VERSION_FULL`), and falls back to `Bukkit.getVersion()` if that call fails. `mc_version` is `Bukkit.getMinecraftVersion()`, the same value as the top-level `minecraft_version`. `api_version` is the leading numeric version from `Bukkit.getBukkitVersion()`, so `26.3.build.273-stable` is stored as `26.3` and `1.21.4-R0.1-SNAPSHOT` is stored as `1.21.4`. HTTP requests still only read the published snapshot.

## Zabbix

Files in `zabbix/`:

| File | Role |
| --- | --- |
| `template_papermc_agent2.yaml` | Zabbix 7.0 template `PaperMC by Zabbix agent 2` |
| `papermc.conf` | Agent 2 drop-in for `/etc/zabbix/zabbix_agent2.d/papermc.conf` |
| `papermc-slp.py` | Server list ping; optional host and port arguments, default `127.0.0.1:25565` |

On the Minecraft host:

```bash
sudo install -d /usr/local/lib/zabbix
sudo install -m 0755 zabbix/papermc-slp.py /usr/local/lib/zabbix/papermc-slp.py
sudo install -m 0644 zabbix/papermc.conf /etc/zabbix/zabbix_agent2.d/papermc.conf
```

Set `Timeout=5` (or higher) in `zabbix_agent2.conf`. The metrics command uses `curl --max-time 3`, and the default agent timeout is 3 seconds.

Log items are active checks. `ServerActive` must point at the Zabbix server, and the agent user must be able to read `latest.log`. `systemctl show` is used for the unit restart count.

```bash
sudo systemctl restart zabbix-agent2
```

Import the template:

1. In Zabbix 7.0, open **Data collection → Templates → Import**.
2. Choose `zabbix/template_papermc_agent2.yaml`.
3. Import it, then link **PaperMC by Zabbix agent 2** to the Minecraft host.

The template expects an agent interface on that host. The TCP check runs on the Zabbix server against the host interface and `{$PAPERMC.PORT}`. The server list ping runs on the host through `papermc.slp[{$PAPERMC.HOST},{$PAPERMC.PORT}]`, which defaults to `127.0.0.1:25565`.

### Macros

| Macro | Default | Use |
| --- | --- | --- |
| `{$PAPERMC.SERVICE}` | `minecraft.service` | systemd unit |
| `{$PAPERMC.DIR}` | `/home/papercraft/papermc` | server directory |
| `{$PAPERMC.LOG}` | `/home/papercraft/papermc/logs/latest.log` | log file for watchdog, OOM, and error counts |
| `{$PAPERMC.HOST}` | `127.0.0.1` | address the local server list ping connects to |
| `{$PAPERMC.PORT}` | `25565` | TCP check from the Zabbix server |
| `{$PAPERMC.TPS.WARN}` / `{$PAPERMC.TPS.HIGH}` | `18` / `15` | five-minute TPS |
| `{$PAPERMC.MSPT.WARN}` / `{$PAPERMC.MSPT.HIGH}` | `45` / `50` | average MSPT, milliseconds |
| `{$PAPERMC.HEAP.WARN}` | `85` | heap used, percent |

Zabbix does not expand a macro inside another macro's value, so `{$PAPERMC.LOG}` is a literal path. If the server directory is not `/home/papercraft/papermc`, set `{$PAPERMC.LOG}` as well as `{$PAPERMC.DIR}`. Override `{$PAPERMC.HOST}` when Paper's `server-ip` in `server.properties` binds a specific interface instead of all addresses or loopback.

### Items and triggers

The master item `papermc.metrics` stores the JSON. Dependent items read TPS (1m/5m/15m), MSPT (avg/p95), players, totals, heap used/max/percent, GC count/time, uptime, server identity, and plugin totals (`papermc.plugins.total` from `$.plugins_total`, `papermc.plugins.enabled` from `$.plugins_enabled`, `papermc.plugins.disabled` from `$.plugins_disabled`). Server items are `papermc.server.software` (`$.server.software`), `papermc.server.version` (`$.server.server_version`), `papermc.server.mc_version` (`$.server.mc_version`), and `papermc.server.api_version` (`$.server.api_version`). A world discovery rule creates per-world chunk, entity, and player items from `$.worlds`. A plugin discovery rule creates per-plugin version, enabled, API version, compatibility, dependency, and file items from `$.plugins`.

Host items cover `minecraft.service` state, restart count, TCP `25565`, server list ping, `latest.log` watchdog/OOM/error counts, and the `crash-reports/` file count.

Triggers:

- service `ActiveState` is not `active` (high)
- server list ping `ok` is 0 (high; suppressed while the service is down)
- TCP port is down (high; suppressed while the service is down)
- TPS 5m below 18 (warning) and below 15 (high)
- MSPT average above 45 ms (warning) and above 50 ms (high)
- heap used above 85% (warning)
- watchdog / overload line in `latest.log` (high)
- `OutOfMemoryError` in `latest.log` (disaster)
- metrics JSON has produced no TPS sample for 5 minutes (warning; suppressed while the service is down)
- plugin `{#PLUGIN.NAME}` is disabled (warning; clears when the plugin is enabled again)
- plugin `{#PLUGIN.NAME}` version changed (info). The expression is `change(...)=1`. Unchanged versions are not stored, so the problem stays until it is closed manually or the daily heartbeat stores the same version again.

World names are low-level discovery macros. A world name that contains a quote will not match the item JSONPath.

### Plugin discovery

`papermc.plugin.discovery` depends on `papermc.metrics` and reads `$.plugins`. The LLD macro `{#PLUGIN.NAME}` is `$.name`.

| Prototype | Key | Type | Notes |
| --- | --- | --- | --- |
| PaperMC plugin [{#PLUGIN.NAME}] version | `papermc.plugin.version["{#PLUGIN.NAME}"]` | Character | JSONPath `$.plugins[?(@.name=='{#PLUGIN.NAME}')].version.first()`, then discard unchanged values with a 1 day heartbeat |
| PaperMC plugin [{#PLUGIN.NAME}] enabled | `papermc.plugin.enabled["{#PLUGIN.NAME}"]` | Numeric unsigned | JSONPath `$.plugins[?(@.name=='{#PLUGIN.NAME}')].enabled.first()`, then boolean to decimal (`true` becomes `1`, `false` becomes `0`). Value map `PaperMC plugin state` shows Enabled and Disabled. |
| PaperMC plugin [{#PLUGIN.NAME}] API version | `papermc.plugin.api_version["{#PLUGIN.NAME}"]` | Character | JSONPath `$.plugins[?(@.name=='{#PLUGIN.NAME}')].api_version.first()`, then discard unchanged values with a 1 day heartbeat |
| PaperMC plugin [{#PLUGIN.NAME}] API compatibility | `papermc.plugin.compatible["{#PLUGIN.NAME}"]` | Numeric float | JSONPath `$.plugins[?(@.name=='{#PLUGIN.NAME}')].compatible.first()`, then discard unchanged values with a 1 day heartbeat. Value map `PaperMC plugin API compatibility` shows Compatible (`1`), Newer than server (`0`), and Not declared (`-1`) |
| PaperMC plugin [{#PLUGIN.NAME}] dependencies | `papermc.plugin.depends["{#PLUGIN.NAME}"]` | Text | JSONPath `$.plugins[?(@.name=='{#PLUGIN.NAME}')].depends.first()`, the JSON array of hard dependency names, then discard unchanged values with a 1 day heartbeat |
| PaperMC plugin [{#PLUGIN.NAME}] file | `papermc.plugin.file["{#PLUGIN.NAME}"]` | Character | JSONPath `$.plugins[?(@.name=='{#PLUGIN.NAME}')].file.first()`, then discard unchanged values with a 1 day heartbeat |

Version and enabled prototypes keep their existing tags and also carry `component: plugin-compat`. The API version, compatibility, dependencies, and file prototypes use those same tags, so a Data overview filtered on `plugin-compat` shows them together. The server items above use the same daily heartbeat.

The enabled prototype carries `PaperMC plugin {#PLUGIN.NAME} is disabled` (warning) when the value is `0`. The version prototype carries `PaperMC plugin {#PLUGIN.NAME} version changed` (info) when `change(...)=1`, with manual close allowed.

A plugin name that contains a quote will not match the item JSONPath. The item key quotes the discovered name, so a name that itself contains a double quote can produce an invalid key.

## Layout

```
src/main/java/dev/radawson/zabbixmetrics/   plugin, sampler, JSON, HTTP server
src/test/java/dev/radawson/zabbixmetrics/   MSPT, JSON, HTTP, and plugin inventory tests
zabbix/                                     template, agent drop-in, SLP script
```
