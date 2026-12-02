package com.countryross.gps.client.waypoint;

import java.util.Locale;

public final class WaypointUtil {
    private WaypointUtil() {}

    public static String formatDistance(double blocks) {
        if (blocks >= 1000.0) return String.format(Locale.ROOT, "%.1f km", blocks / 1000.0);
        return Math.round(blocks) + " m";
    }
}
