package dev.radawson.zabbixmetrics;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.util.ArrayList;
import java.util.List;

public record JvmMetrics(
        long heapUsedBytes,
        long heapCommittedBytes,
        long heapMaxBytes,
        double heapUsedPct,
        long nonHeapUsedBytes,
        long gcTotalCount,
        long gcTotalTimeMs,
        List<Gc> collectors
) {
    public JvmMetrics {
        collectors = collectors == null ? List.of() : List.copyOf(collectors);
    }

    public record Gc(String name, long count, long timeMs) {
        public Gc {
            name = name == null ? "" : name;
        }
    }

    public static JvmMetrics empty() {
        return new JvmMetrics(0L, 0L, 0L, 0d, 0L, 0L, 0L, List.of());
    }

    public static JvmMetrics capture() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        MemoryUsage nonHeap = ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage();
        long used = Math.max(0L, heap.getUsed());
        long committed = Math.max(0L, heap.getCommitted());
        long max = heap.getMax();
        double pct = max > 0L ? Numbers.round(used * 100d / max, 2) : 0d;
        long totalCount = 0L;
        long totalTime = 0L;
        List<Gc> collectors = new ArrayList<>();
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            long count = Math.max(0L, bean.getCollectionCount());
            long time = Math.max(0L, bean.getCollectionTime());
            totalCount += count;
            totalTime += time;
            collectors.add(new Gc(bean.getName(), count, time));
        }
        return new JvmMetrics(
                used,
                committed,
                max,
                pct,
                Math.max(0L, nonHeap.getUsed()),
                totalCount,
                totalTime,
                collectors
        );
    }
}
