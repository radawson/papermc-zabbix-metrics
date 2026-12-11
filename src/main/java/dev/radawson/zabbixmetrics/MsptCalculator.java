package dev.radawson.zabbixmetrics;

import java.util.Arrays;

/**
 * MSPT from Paper's tick-time sample.
 *
 * <p>{@code Bukkit.getTickTimes()} is a nanosecond sample, zero-filled until the
 * server has completed that many ticks. Zeros and negative values are ignored so
 * startup slots do not pull the average down. p95 is the nearest-rank percentile:
 * index {@code ceil(0.95 * n) - 1} on the sorted positive samples.
 */
public final class MsptCalculator {
    private static final double PERCENTILE = 0.95d;
    private static final double NANOS_PER_MILLI = 1_000_000d;
    private static final Result ZERO = new Result(0d, 0d);

    private MsptCalculator() {
    }

    public record Result(double avgMillis, double p95Millis) {
    }

    public static Result compute(long[] tickTimesNanos) {
        if (tickTimesNanos == null || tickTimesNanos.length == 0) {
            return ZERO;
        }
        int count = 0;
        for (long tick : tickTimesNanos) {
            if (tick > 0L) {
                count++;
            }
        }
        if (count == 0) {
            return ZERO;
        }
        long[] samples = new long[count];
        int index = 0;
        for (long tick : tickTimesNanos) {
            if (tick > 0L) {
                samples[index++] = tick;
            }
        }
        Arrays.sort(samples);
        double sumNanos = 0d;
        for (long sample : samples) {
            sumNanos += sample;
        }
        double avgMillis = Numbers.round((sumNanos / samples.length) / NANOS_PER_MILLI, 3);
        int rank = (int) Math.ceil(PERCENTILE * samples.length) - 1;
        if (rank < 0) {
            rank = 0;
        } else if (rank >= samples.length) {
            rank = samples.length - 1;
        }
        double p95Millis = Numbers.round(samples[rank] / NANOS_PER_MILLI, 3);
        return new Result(avgMillis, p95Millis);
    }
}
