package io.github.bubbagum88.questshell.core;

/**
 * The time zones Settings offers on LineageOS (spec 27's time zone item), as
 * tz database ids. The root helper accepts only these. Pure Java.
 */
public final class TimeZones {
    private TimeZones() {}

    /** {label, id}, west to east. */
    public static final String[][] ALL = {
            {"Honolulu", "Pacific/Honolulu"}, {"Anchorage", "America/Anchorage"},
            {"Los Angeles", "America/Los_Angeles"}, {"Denver", "America/Denver"},
            {"Mexico City", "America/Mexico_City"}, {"Chicago", "America/Chicago"},
            {"New York", "America/New_York"}, {"Toronto", "America/Toronto"},
            {"Buenos Aires", "America/Argentina/Buenos_Aires"}, {"Sao Paulo", "America/Sao_Paulo"},
            {"UTC", "UTC"}, {"London", "Europe/London"}, {"Paris", "Europe/Paris"},
            {"Berlin", "Europe/Berlin"}, {"Madrid", "Europe/Madrid"}, {"Rome", "Europe/Rome"},
            {"Cairo", "Africa/Cairo"}, {"Johannesburg", "Africa/Johannesburg"},
            {"Istanbul", "Europe/Istanbul"}, {"Moscow", "Europe/Moscow"}, {"Dubai", "Asia/Dubai"},
            {"Kolkata", "Asia/Kolkata"}, {"Bangkok", "Asia/Bangkok"}, {"Shanghai", "Asia/Shanghai"},
            {"Tokyo", "Asia/Tokyo"}, {"Seoul", "Asia/Seoul"}, {"Sydney", "Australia/Sydney"},
            {"Auckland", "Pacific/Auckland"},
    };

    public static boolean allowed(String id) {
        for (String[] row : ALL) if (row[1].equals(id)) return true;
        return false;
    }

    /** The id in a property value, or null when it isn't one of ours (a zone set elsewhere). */
    public static String normalise(String value) {
        if (value == null) return null;
        String id = value.trim();
        return allowed(id) ? id : null;
    }
}
