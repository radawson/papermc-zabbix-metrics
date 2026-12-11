package dev.radawson.zabbixmetrics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MsptCalculatorTest {
    @Test
    void nullEmptyAndNonPositiveSamplesAreZero() {
        assertEquals(new MsptCalculator.Result(0d, 0d), MsptCalculator.compute(null));
        assertEquals(new MsptCalculator.Result(0d, 0d), MsptCalculator.compute(new long[0]));
        assertEquals(new MsptCalculator.Result(0d, 0d), MsptCalculator.compute(new long[] {0L, -1L, 0L}));
    }

    @Test
    void ignoresZeroSlotsAndUsesNearestRankP95() {
        long[] ticks = new long[20];
        for (int i = 0; i < 20; i++) {
            ticks[i] = millis(i + 1);
        }
        long[] withZeros = new long[ticks.length + 3];
        withZeros[0] = 0L;
        System.arraycopy(ticks, 0, withZeros, 1, ticks.length);
        withZeros[withZeros.length - 2] = -5L;
        withZeros[withZeros.length - 1] = 0L;

        MsptCalculator.Result result = MsptCalculator.compute(withZeros);

        assertEquals(10.5d, result.avgMillis());
        assertEquals(19d, result.p95Millis());
    }

    @Test
    void singleSampleIsBothAverageAndP95() {
        MsptCalculator.Result result = MsptCalculator.compute(new long[] {0L, millis(40), 0L});
        assertEquals(40d, result.avgMillis());
        assertEquals(40d, result.p95Millis());
    }

    @Test
    void twoSamplesUseTheHigherValueForP95() {
        MsptCalculator.Result result = MsptCalculator.compute(new long[] {millis(60), millis(40)});
        assertEquals(50d, result.avgMillis());
        assertEquals(60d, result.p95Millis());
    }

    @Test
    void roundsSubMillisecondSamplesToThreeDecimals() {
        MsptCalculator.Result result = MsptCalculator.compute(new long[] {1_234_567L});
        assertEquals(1.235d, result.avgMillis());
        assertEquals(1.235d, result.p95Millis());
    }

    @Test
    void doesNotMutateTheInputArray() {
        long[] ticks = {millis(30), millis(10), 0L};
        long[] original = ticks.clone();
        MsptCalculator.compute(ticks);
        assertArrayEquals(original, ticks);
    }

    private static long millis(long value) {
        return value * 1_000_000L;
    }
}
