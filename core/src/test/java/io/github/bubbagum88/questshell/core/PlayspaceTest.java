package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlayspaceTest {
    /** A 2 m square walked at 5 cm steps. */
    private static PlayArea square() {
        int per = 40;
        float[] xs = new float[per * 4], zs = new float[per * 4];
        for (int i = 0; i < per; i++) {
            float t = -1f + 2f * i / per;
            xs[i] = t; zs[i] = -1f;
            xs[per + i] = 1f; zs[per + i] = t;
            xs[2 * per + i] = -t; zs[2 * per + i] = 1f;
            xs[3 * per + i] = -1f; zs[3 * per + i] = -t;
        }
        return PlayArea.fromTrace(xs, zs);
    }

    @Test public void floorLine() {
        assertEquals("floor -1.234", Playspace.floor(-1.2341f));
        assertTrue(Playspace.valid(Playspace.floor(-1.2341f)));
        assertNull(Playspace.floor(Float.NaN));
        assertNull(Playspace.floor(50f));
    }

    @Test public void boundaryIsValidAndCapped() {
        PlayArea a = square();
        assertNotNull(a);
        String line = Playspace.boundary(a);
        assertNotNull(line);
        assertTrue(Playspace.valid(line));
        int points = (line.split(" ").length - 1) / 2;
        assertTrue(points >= 3 && points <= Playspace.MAX_POINTS);
    }

    @Test public void validRejectsAnythingElse() {
        assertTrue(Playspace.valid("floor_reset"));
        assertTrue(Playspace.valid("boundary_clear"));
        assertFalse(Playspace.valid("floor"));
        assertFalse(Playspace.valid("floor 1.0; rm -rf /"));
        assertFalse(Playspace.valid("floor 1e5"));
        assertFalse(Playspace.valid("boundary 0.0 0.0 1.0 0.0"));        // 2 points
        assertFalse(Playspace.valid("boundary 0.0 0.0 1.0 0.0 1.0"));    // odd count
        assertFalse(Playspace.valid("reboot"));
        assertFalse(Playspace.valid(null));
    }

    @Test public void parsesStatus() {
        Playspace.Status s = Playspace.parse("version 1\nfloor_set 1\nlift_m 1.52\nbounds_m 2.0 1.5\n"
                + "boundary -1 -1 1 -1 1 1 -1 1\nsomething_new 3\n");
        assertNotNull(s);
        assertTrue(s.floorSet);
        assertEquals(1.52f, s.liftM, 1e-6);
        assertEquals(2.0f, s.boundsW, 1e-6);
        assertEquals(1.5f, s.boundsD, 1e-6);
        assertTrue(s.hasBoundary());
        assertEquals(4, s.boundaryX.length);
        assertEquals(1f, s.boundaryZ[2], 1e-6);
    }

    @Test public void refusesOtherVersions() {
        assertNull(Playspace.parse("version 2\nfloor_set 1\n"));
        assertNull(Playspace.parse(""));
        assertNull(Playspace.parse(null));
    }
}
