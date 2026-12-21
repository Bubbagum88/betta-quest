package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StickScrollTest {
    @Test public void aRestingOrBarelyTiltedStickNeverScrolls() {
        assertEquals(0f, StickScroll.lines(0f, 0.014f), 0f);
        assertEquals(0f, StickScroll.lines(0.2f, 0.014f), 0f);
        assertEquals(0f, StickScroll.lines(-0.15f, 0.014f), 0f);
    }

    @Test public void fullTiltScrollsAtTheTopSpeed() {
        assertEquals(0.8f, StickScroll.lines(1f, 0.1f), 1e-5f);
    }

    @Test public void upIsPositiveAndDownIsNegative() {
        assertTrue(StickScroll.lines(0.8f, 0.014f) > 0f);
        assertTrue(StickScroll.lines(-0.8f, 0.014f) < 0f);
        assertEquals(-StickScroll.lines(0.8f, 0.014f), StickScroll.lines(-0.8f, 0.014f), 1e-6f);
    }

    @Test public void moreTiltIsFaster() {
        assertTrue(StickScroll.lines(0.9f, 0.014f) > StickScroll.lines(0.5f, 0.014f));
    }

    @Test public void aLongStallIsCapped() {
        assertEquals(StickScroll.lines(1f, 0.1f), StickScroll.lines(1f, 2f), 0f);
    }

    @Test public void noElapsedTimeScrollsNothing() {
        assertEquals(0f, StickScroll.lines(1f, 0f), 0f);
    }
}
