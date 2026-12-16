package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ShadeTest {
    @Test public void zeroKeepsColour() { assertEquals(0xFF336699, Shade.shift(0xFF336699, 0f)); }
    @Test public void fullLightIsWhiteKeepingAlpha() { assertEquals(0x80FFFFFF, Shade.shift(0x80336699, 1f)); }
    @Test public void fullDarkIsBlack() { assertEquals(0xFF000000, Shade.shift(0xFF336699, -1f)); }
    @Test public void halfLightMovesHalfway() { assertEquals(0xFF808080, Shade.shift(0xFF000000, 0.5f)); }
    @Test public void amountIsClamped() { assertEquals(0xFFFFFFFF, Shade.shift(0xFF336699, 5f)); }
}
