package dev.radawson.zabbixmetrics;

final class Numbers {
    private Numbers() {
    }

    static double finite(double value) {
        return Double.isFinite(value) ? value : 0d;
    }

    static double round(double value, int places) {
        if (!Double.isFinite(value)) {
            return 0d;
        }
        double scale = Math.pow(10, places);
        return Math.round(value * scale) / scale;
    }
}
