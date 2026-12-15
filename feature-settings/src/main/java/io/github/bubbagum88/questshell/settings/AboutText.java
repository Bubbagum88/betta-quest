package io.github.bubbagum88.questshell.settings;

import io.github.bubbagum88.questshell.core.SystemProps;

/** The About page's lines from the helper's answers. Pure Java. */
final class AboutText {
    private AboutText() {}

    /** The helper lines that read every About property, in display order. */
    static String[] commands() {
        String[] out = new String[SystemProps.ABOUT.length];
        for (int i = 0; i < out.length; i++) out[i] = SystemProps.command(SystemProps.ABOUT[i][1]);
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
        text.append("Betta: ").append(bettaVersion == null || bettaVersion.isEmpty() ? "unknown" : bettaVersion);
        return text.toString();
    }
}
