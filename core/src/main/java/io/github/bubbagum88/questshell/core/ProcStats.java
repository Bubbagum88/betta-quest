package io.github.bubbagum88.questshell.core;

/** Parses the kernel's stat files for the bar's debug readout (spec 51 section 3). Pure, so it is tested. */
public final class ProcStats {
    private ProcStats() {}

    /** Total CPU ticks from the first ("cpu ...") line of /proc/stat, or -1. */
    public static long totalTicks(String statFirstLine) {
        if (statFirstLine == null || !statFirstLine.startsWith("cpu")) return -1;
        String[] f = statFirstLine.trim().split("\\s+");
        long sum = 0;
        for (int i = 1; i < f.length; i++) {
            try { sum += Long.parseLong(f[i]); } catch (NumberFormatException e) { return -1; }
        }
        return sum;
    }

    /** utime + stime from a /proc/PID/stat line, or -1. The name field may contain spaces, so parse after its ")". */
    public static long processTicks(String procStat) {
        if (procStat == null) return -1;
        int close = procStat.lastIndexOf(')');
        if (close < 0) return -1;
        String[] f = procStat.substring(close + 1).trim().split("\\s+");
        // after ")": state is field 3, so utime (14) is index 11 and stime (15) index 12
        if (f.length < 13) return -1;
        try { return Long.parseLong(f[11]) + Long.parseLong(f[12]); } catch (NumberFormatException e) { return -1; }
    }

    /** The process's CPU share as the spec gives it: cores * 100 * process delta / total delta, halved. */
    public static float cpuPercent(long processDelta, long totalDelta, int cores) {
        if (totalDelta <= 0 || processDelta < 0) return 0f;
        return (cores * 100.0f * processDelta / totalDelta) / 2.0f;
    }

    /** The two readout lines: CPU with one decimal, then memory in MiB. */
    public static String readout(float cpuPercent, long pssMiB) {
        return String.format(java.util.Locale.US, "%.1f%%\n%dMB", cpuPercent, pssMiB);
    }
}
