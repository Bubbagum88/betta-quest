package io.github.bubbagum88.questshell.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TweakTest {
    private static Tweak.Control control(String state) {
        Tweak.Control c = new Tweak.Control();
        c.state = Tweak.pattern(state);
        return c;
    }

    @Test
    public void switchStateMatchesAnyLineAsQeDoes() {
        // QE's OS-update switch: both lines must be as stated.
        Tweak.Control c = control("^ota=false\\nupdater=disabled$");
        assertTrue(c.isOn("ota=false\nupdater=disabled"));
        assertFalse(c.isOn("ota=true\nupdater=disabled"));
        assertTrue(control("^enabled\\s+1$").isOn("colour #66CCFF\nenabled 1\nstrength 0.7"));
    }

    @Test
    public void choiceShowsTheOptionTheCheckReports() {
        Tweak.Control c = control("^strength\\s+(\\S+)$");
        c.options.add(new String[] {"Light", "0.4"});
        c.options.add(new String[] {"Medium", "0.7"});
        assertEquals("0.7", c.current("enabled 1\nstrength 0.7"));
        assertEquals(1, c.chosen("enabled 1\nstrength 0.7"));
        assertEquals(-1, c.chosen("strength 0.9"));
        assertNull(c.current("nothing"));
    }

    @Test
    public void colourChoiceIgnoresCase() {
        Tweak.Control c = control("^colour\\s+(#[0-9A-Fa-f]{6})$");
        c.options.add(new String[] {"Ice blue", "#66CCFF"});
        assertEquals(0, c.chosen("colour #66ccff"));
    }

    @Test
    public void choiceCommandFillsTheValue() {
        Tweak.Control c = new Tweak.Control();
        c.run = "ptcolor set '{value}'";
        assertEquals("ptcolor set '#FFB347'", c.command("#FFB347"));
    }

    @Test
    public void wrappedCheckReportsItsOwnExitCode() {
        String out = "tool=/system/bin/x\n__exit=3\n";
        assertEquals(3, Tweak.exitCode(out));
        assertEquals("tool=/system/bin/x", Tweak.checkOutput(out));
        assertEquals(-1, Tweak.exitCode("no exit line"));
        Tweak t = new Tweak();
        t.check = "echo hi";
        assertEquals("( echo hi ) 2>&1; echo \"__exit=$?\"", t.wrappedCheck());
    }

    @Test
    public void areasGoOnSpec08Pages() {
        Tweak t = new Tweak();
        t.area = "Passthrough";
        assertEquals("display", t.page());
        t.area = "Updates";
        assertEquals("system", t.page());
        t.area = "Something new";
        assertEquals("system", t.page());
    }
}
