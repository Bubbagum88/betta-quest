package io.github.bubbagum88.questshell.settings;

import io.github.bubbagum88.questshell.core.SystemProps;

/** The About page's lines from the helper's answers (spec 27: build, versions, MAC address, legal). Pure Java. */
final class AboutText {
    private AboutText() {}

    /** Read after the properties: the Wi-Fi hardware address. */
    static final String MAC_COMMAND = "get mac";

    /** The licence line: this build is open source, with no Meta terms of service to show. */
    static final String LEGAL = "Betta is free software under the GNU GPL version 3, source at "
            + "github.com/Bubbagum88/betta-quest. LineageOS and Android are open source; "
            + "their licences are in Android's own settings.";

    /** The helper lines that read every About property, then the address, in display order. */
    static String[] commands() {
        int n = SystemProps.ABOUT.length;
        String[] out = new String[n + 1];
        for (int i = 0; i < n; i++) out[i] = SystemProps.command(SystemProps.ABOUT[i][1]);
        out[n] = MAC_COMMAND;
        return out;
    }

    /**
     * "Label: value" lines, one per property, then Betta's own version. A
     * property the helper couldn't read, or that is empty, shows "unknown".
     */
    static String lines(String[] answers, String bettaVersion) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < SystemProps.ABOUT.length; i++) {
            String a = answers != null && i < answers.length ? answers[i] : null;
            String value = a != null && a.startsWith("ok ") ? a.substring(3).trim() : "";
            if (value.isEmpty() || value.equals("-")) value = "unknown";
            text.append(SystemProps.ABOUT[i][0]).append(": ").append(value).append('\n');
        }
        int n = SystemProps.ABOUT.length;
        String mac = answers != null && answers.length > n && answers[n] != null && answers[n].startsWith("ok ")
                ? answers[n].substring(3).trim() : "";
        text.append("Wi-Fi MAC address: ").append(mac.isEmpty() || mac.equals("-") ? "unknown" : mac).append('\n');
        text.append("Betta: ").append(bettaVersion == null || bettaVersion.isEmpty() ? "unknown" : bettaVersion);
        text.append("\n\n").append(LEGAL);
        return text.toString();
    }
}
