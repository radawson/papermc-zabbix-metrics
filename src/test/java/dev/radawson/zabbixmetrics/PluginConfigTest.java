package dev.radawson.zabbixmetrics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginConfigTest {
    @Test
    void blankBindUsesLocalhostDefaults() {
        PluginConfig config = PluginConfig.parse("  ", 9150, 5);
        assertEquals("127.0.0.1", config.bindAddress().getHostAddress());
        assertTrue(config.loopback());
        assertEquals(100L, config.intervalTicks());
    }

    @Test
    void rejectsPortsAndIntervalsOutsideTheSupportedRange() {
        assertThrows(IllegalArgumentException.class, () -> PluginConfig.parse("127.0.0.1", 0, 5));
        assertThrows(IllegalArgumentException.class, () -> PluginConfig.parse("127.0.0.1", 70000, 5));
        assertThrows(IllegalArgumentException.class, () -> PluginConfig.parse("127.0.0.1", 9150, 0));
        assertThrows(IllegalArgumentException.class, () -> PluginConfig.parse("127.0.0.1", 9150, 3601));
    }

    @Test
    void rejectsAnUnparseableAddress() {
        assertThrows(IllegalArgumentException.class, () -> PluginConfig.parse("999.1.1.1", 9150, 5));
    }
}
