package dev.radawson.zabbixmetrics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JvmMetricsTest {
    @Test
    void captureTotalsMatchTheCollectorList() {
        JvmMetrics metrics = JvmMetrics.capture();
        long count = 0L;
        long time = 0L;
        for (JvmMetrics.Gc collector : metrics.collectors()) {
            assertTrue(collector.count() >= 0L);
            assertTrue(collector.timeMs() >= 0L);
            count += collector.count();
            time += collector.timeMs();
        }
        assertEquals(count, metrics.gcTotalCount());
        assertEquals(time, metrics.gcTotalTimeMs());
        assertTrue(metrics.heapUsedBytes() >= 0L);
        assertTrue(metrics.heapCommittedBytes() >= 0L);
        assertTrue(metrics.nonHeapUsedBytes() >= 0L);
        if (metrics.heapMaxBytes() > 0L) {
            double expected = Numbers.round(metrics.heapUsedBytes() * 100d / metrics.heapMaxBytes(), 2);
            assertEquals(expected, metrics.heapUsedPct());
        } else {
            assertEquals(0d, metrics.heapUsedPct());
        }
    }
}
