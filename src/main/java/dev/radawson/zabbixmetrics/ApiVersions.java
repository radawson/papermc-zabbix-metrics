package dev.radawson.zabbixmetrics;

/**
 * Plugin {@code api-version} values compared with the server API version.
 *
 * <p>Each dot-separated component is an integer. A missing component is zero,
 * so {@code 1.21} and {@code 1.21.0} are the same version. {@code 1.13},
 * {@code 1.21}, and {@code 26.3} compare numerically.
 */
final class ApiVersions {
    private ApiVersions() {
    }

    /**
     * Declared plugin api-version, or {@code ""} when none is set.
     */
    static String declared(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.isEmpty() || "none".equalsIgnoreCase(value)) {
            return "";
        }
        return value;
    }

    /**
     * Leading numeric API version from {@code Bukkit.getBukkitVersion()}.
     * {@code 26.3.build.273-stable} becomes {@code 26.3}.
     * {@code 1.21.4-R0.1-SNAPSHOT} becomes {@code 1.21.4}.
     */
    static String serverApi(String bukkitVersion) {
        if (bukkitVersion == null) {
            return "";
        }
        String value = bukkitVersion.trim();
        int build = value.indexOf(".build.");
        if (build >= 0) {
            value = value.substring(0, build);
        } else {
            int dash = value.indexOf('-');
            if (dash >= 0) {
                value = value.substring(0, dash);
            }
        }
        return components(value) == null ? "" : value;
    }

    /**
     * @return 1 when {@code declaredApi} is no newer than {@code serverApi},
     * 0 when it is newer, -1 when {@code declaredApi} is not a numeric version
     */
    static int compatible(String declaredApi, String serverApi) {
        int[] plugin = components(declaredApi);
        int[] server = components(serverApi);
        if (plugin == null || server == null) {
            return -1;
        }
        return compare(plugin, server) > 0 ? 0 : 1;
    }

    private static int[] components(String version) {
        if (version == null) {
            return null;
        }
        String value = version.trim();
        if (value.isEmpty() || "none".equalsIgnoreCase(value)) {
            return null;
        }
        String[] parts = value.split("\\.", -1);
        if (parts.length == 0) {
            return null;
        }
        int[] numbers = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty() || !digits(part)) {
                return null;
            }
            try {
                numbers[i] = Integer.parseInt(part);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return numbers;
    }

    private static boolean digits(String part) {
        for (int i = 0; i < part.length(); i++) {
            char current = part.charAt(i);
            if (current < '0' || current > '9') {
                return false;
            }
        }
        return true;
    }

    private static int compare(int[] left, int[] right) {
        int length = Math.max(left.length, right.length);
        for (int i = 0; i < length; i++) {
            int a = i < left.length ? left[i] : 0;
            int b = i < right.length ? right[i] : 0;
            if (a != b) {
                return Integer.compare(a, b);
            }
        }
        return 0;
    }
}
