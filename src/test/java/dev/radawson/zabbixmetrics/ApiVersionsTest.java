package dev.radawson.zabbixmetrics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiVersionsTest {
    @Test
    void comparesNumericComponents() {
        assertEquals(1, ApiVersions.compatible("1.21", "26.3"));
        assertEquals(1, ApiVersions.compatible("26.3", "26.3"));
        assertEquals(1, ApiVersions.compatible("1.13", "1.21"));
        assertEquals(1, ApiVersions.compatible("1.13", "26.3"));
        assertEquals(0, ApiVersions.compatible("1.21", "1.13"));
        assertEquals(0, ApiVersions.compatible("26.4", "26.3"));
        assertEquals(0, ApiVersions.compatible("26.10", "26.3"));
        assertEquals(1, ApiVersions.compatible("1.21", "1.21.0"));
        assertEquals(1, ApiVersions.compatible("1.21", "1.21.1"));
        assertEquals(0, ApiVersions.compatible("1.21.1", "1.21"));
        assertEquals(-1, ApiVersions.compatible("", "26.3"));
        assertEquals(-1, ApiVersions.compatible(null, "26.3"));
        assertEquals(-1, ApiVersions.compatible("none", "26.3"));
        assertEquals(-1, ApiVersions.compatible("1.21", ""));
        assertEquals(-1, ApiVersions.compatible("foo", "26.3"));
    }

    @Test
    void normalizesTheBukkitVersionToTheApiVersion() {
        assertEquals("26.3", ApiVersions.serverApi("26.3.build.273-stable"));
        assertEquals("26.1.2", ApiVersions.serverApi("26.1.2.build.63-stable"));
        assertEquals("1.21.4", ApiVersions.serverApi("1.21.4-R0.1-SNAPSHOT"));
        assertEquals("26.3", ApiVersions.serverApi("26.3-R0.1-SNAPSHOT"));
        assertEquals("26.3", ApiVersions.serverApi(" 26.3 "));
        assertEquals("", ApiVersions.serverApi(""));
        assertEquals("", ApiVersions.serverApi(null));
        assertEquals("26.3", ApiVersions.declared(" 26.3 "));
        assertEquals("", ApiVersions.declared(" none "));
        assertEquals("", ApiVersions.declared(null));
        assertEquals(1, ApiVersions.compatible("1.21", ApiVersions.serverApi("26.3.build.273-stable")));
        assertEquals(0, ApiVersions.compatible("26.4", ApiVersions.serverApi("26.3.build.273-stable")));
        assertEquals(1, ApiVersions.compatible("26.3", ApiVersions.serverApi("26.3.build.273-stable")));
    }
}
