package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GuardianSetupTest {
    /** Walks a circle of radius r at 2 cm steps. */
    private static void walkCircle(GuardianSetup g, float r) {
        for (int i = 0; i <= 400; i++) {
            double t = 2 * Math.PI * i / 400;
            g.sample((float) (r * Math.cos(t)), (float) (r * Math.sin(t)));
        }
    }

    @Test public void wholeFlow() {
        GuardianSetup g = new GuardianSetup();
        assertFalse(g.startTrace());                       // floor first
        assertEquals("floor -1.550", g.touchFloor(-1.5f));  // grip 5 cm above the floor
        assertEquals(GuardianSetup.Step.TRACE, g.step());
        assertTrue(g.startTrace());
        walkCircle(g, 1.2f);
        assertTrue(g.finishTrace());
        assertEquals(GuardianSetup.Step.CONFIRM, g.step());
        String line = g.confirm();
        assertNotNull(line);
        assertTrue(Playspace.valid(line));
        assertEquals(GuardianSetup.Step.DONE, g.step());
    }

    @Test public void samplesAreSpaced() {
        GuardianSetup g = new GuardianSetup();
        g.touchFloor(-1.5f);
        g.startTrace();
        assertTrue(g.sample(0, 0));
        assertFalse(g.sample(0.01f, 0));
        assertTrue(g.sample(0.06f, 0));
        assertEquals(2, g.samples());
    }

    @Test public void tooSmallTraceGoesBack() {
        GuardianSetup g = new GuardianSetup();
        g.touchFloor(-1.5f);
        g.startTrace();
        walkCircle(g, 0.3f);                               // well under 1 m²
        assertFalse(g.finishTrace());
        assertEquals(GuardianSetup.Step.TRACE, g.step());
        assertNull(g.confirm());
    }

    @Test public void redoKeepsFloor() {
        GuardianSetup g = new GuardianSetup();
        g.touchFloor(-1.5f);
        g.startTrace();
        walkCircle(g, 1.2f);
        g.finishTrace();
        g.redo();
        assertEquals(GuardianSetup.Step.TRACE, g.step());
        assertNull(g.area());
    }

    @Test public void appliedChecksStatus() {
        GuardianSetup g = new GuardianSetup();
        g.touchFloor(-1.5f);
        assertFalse(g.applied(Playspace.parse("version 1\nfloor_set 0\n")));
        assertTrue(g.applied(Playspace.parse("version 1\nfloor_set 1\n")));
        g.startTrace();
        walkCircle(g, 1.2f);
        g.finishTrace();
        g.confirm();
        assertFalse(g.applied(Playspace.parse("version 1\nfloor_set 1\n")));
        assertTrue(g.applied(Playspace.parse("version 1\nfloor_set 1\nboundary -1 -1 1 -1 1 1 -1 1\n")));
    }
}
