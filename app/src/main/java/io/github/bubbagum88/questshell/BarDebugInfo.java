package io.github.bubbagum88.questshell;

/** Lines for the debug tab's details window: what the two-line readout cannot hold. */
final class BarDebugInfo {
    private BarDebugInfo() {}

    /** Monado's once-a-second frame timing (three lines of key=value text), or why it is missing. */
    static String frameTimes() {
        java.io.File file = new java.io.File("/dev/q1track/frametimes");
        StringBuilder out = new StringBuilder("Frame timing:");
        if (!file.exists()) return out.append(" not available (the runtime does not write /dev/q1track/frametimes)").toString();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(file))) {
            String line;
            int n = 0;
            while ((line = r.readLine()) != null && n++ < 3) out.append("\n  ").append(line);
            if (n == 0) out.append(" file is empty");
        } catch (java.io.IOException | SecurityException e) {
            out.append(" unreadable (").append(e.getMessage()).append(')');
        }
        return out.toString();
    }

    /** The headset's IPv4 address on Wi-Fi, or "not connected". */
    static String wifiAddress() {
        try {
            for (java.util.Enumeration<java.net.NetworkInterface> e = java.net.NetworkInterface.getNetworkInterfaces();
                 e != null && e.hasMoreElements(); ) {
                java.net.NetworkInterface ni = e.nextElement();
                if (!ni.getName().startsWith("wlan") || !ni.isUp()) continue;
                for (java.util.Enumeration<java.net.InetAddress> a = ni.getInetAddresses(); a.hasMoreElements(); ) {
                    java.net.InetAddress addr = a.nextElement();
                    if (addr instanceof java.net.Inet4Address) return addr.getHostAddress();
                }
            }
        } catch (java.net.SocketException ignored) {
        }
        return "not connected";
    }

    /** address:port for adb over Wi-Fi, or "off". */
    static String adbEndpoint() {
        String port = null;
        try {
            Process p = new ProcessBuilder("getprop", "service.adb.tcp.port").redirectErrorStream(true).start();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                port = r.readLine();
            }
        } catch (java.io.IOException ignored) {
        }
        if (port == null || port.trim().isEmpty() || "-1".equals(port.trim()) || "0".equals(port.trim())) return "off";
        String ip = wifiAddress();
        return ("not connected".equals(ip) ? "?" : ip) + ":" + port.trim();
    }
}
