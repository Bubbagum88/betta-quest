package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AboutTextTest {
    @Test
    public void asksForEveryProperty() {
        String[] c = AboutText.commands();
        assertEquals(6, c.length);
        assertEquals("get mac", c[5]);
        assertEquals("prop ro.build.display.id", c[0]);
    }

    @Test
    public void showsAnswersAndMarksTheRestUnknown() {
        String text = AboutText.lines(new String[] {"ok lineage-17.1-test", "ok 17.1-2026", "err no", "ok -", null, "ok aa:bb:cc:dd:ee:ff"}, "0.40 (40)");
        String[] lines = text.split("\n");
        assertEquals("Build: lineage-17.1-test", lines[0]);
        assertEquals("LineageOS: 17.1-2026", lines[1]);
        assertEquals("Android: unknown", lines[2]);
        assertEquals("Security patch: unknown", lines[3]);
        assertEquals("Model: unknown", lines[4]);
        assertEquals("Wi-Fi MAC address: aa:bb:cc:dd:ee:ff", lines[5]);
        assertEquals("Betta: 0.40 (40)", lines[6]);
        assertTrue(text.contains("GNU GPL version 3"));
    }

    @Test
    public void noHelperAtAll() {
        String text = AboutText.lines(null, null);
        assertTrue(text.contains("Wi-Fi MAC address: unknown\nBetta: unknown"));
        assertTrue(text.endsWith(AboutText.LEGAL));
    }
}
