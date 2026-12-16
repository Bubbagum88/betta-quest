package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AboutTextTest {
    @Test
    public void asksForEveryProperty() {
        String[] c = AboutText.commands();
        assertEquals(5, c.length);
        assertEquals("prop ro.build.display.id", c[0]);
    }

    @Test
    public void showsAnswersAndMarksTheRestUnknown() {
        String text = AboutText.lines(new String[] {"ok lineage-17.1-test", "ok 17.1-2026", "err no", "ok -", null}, "0.40 (40)");
        String[] lines = text.split("\n");
        assertEquals("Build: lineage-17.1-test", lines[0]);
        assertEquals("LineageOS: 17.1-2026", lines[1]);
        assertEquals("Android: unknown", lines[2]);
        assertEquals("Security patch: unknown", lines[3]);
        assertEquals("Model: unknown", lines[4]);
        assertEquals("Betta: 0.40 (40)", lines[5]);
    }

    @Test
    public void noHelperAtAll() {
        assertTrue(AboutText.lines(null, null).endsWith("Betta: unknown"));
    }
}
