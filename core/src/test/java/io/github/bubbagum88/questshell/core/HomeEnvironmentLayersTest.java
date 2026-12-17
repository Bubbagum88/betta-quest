package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.*;

import org.junit.Test;

public class HomeEnvironmentLayersTest {
    private static final String DOME = "apk://com.oculus.environment.prod.dome/assets/scene.zip";
    private static final String MINE = "apk://com.example.home/assets/scene.zip";

    @Test public void selectedThenDefaultThenFallback() {
        assertEquals(MINE, HomeEnvironmentLayers.resolve(MINE, DOME, "x"));
        assertEquals(DOME, HomeEnvironmentLayers.resolve("", DOME, "x"));
        assertEquals(DOME, HomeEnvironmentLayers.resolve("default", DOME, "x"));
        assertEquals("x", HomeEnvironmentLayers.resolve(null, " ", "x"));
        assertEquals("x", HomeEnvironmentLayers.resolve("default", "default", "x"));
        assertTrue(HomeEnvironmentLayers.fillsSelected(""));
        assertFalse(HomeEnvironmentLayers.fillsSelected("default"));
    }

    @Test public void imagesGoToTheBackgroundSlot() {
        assertEquals(HomeEnvironmentLayers.Slot.BACKGROUND, HomeEnvironmentLayers.slotFor("file:///sdcard/sky.KTX"));
        assertEquals(HomeEnvironmentLayers.Slot.BACKGROUND, HomeEnvironmentLayers.slotFor("https://x/y.jpg?z=1"));
        assertEquals(HomeEnvironmentLayers.Slot.SCENE, HomeEnvironmentLayers.slotFor(DOME));
        assertEquals(HomeEnvironmentLayers.Slot.SCENE, HomeEnvironmentLayers.slotFor(null));
    }

    @Test public void earlierLayersWinEachField() {
        HomeEnvironmentLayers.Layer guardian = new HomeEnvironmentLayers.Layer().scene("guardian").modulate(0.5f);
        HomeEnvironmentLayers.Layer selected = new HomeEnvironmentLayers.Layer().scene(MINE).sound("wind", 0.7f);
        HomeEnvironmentLayers.Layer base = new HomeEnvironmentLayers.Layer().scene(DOME).background("sky.ktx");
        HomeEnvironmentLayers.Layer m = HomeEnvironmentLayers.merge(guardian, null, selected, base);
        assertEquals("guardian", m.scene);
        assertEquals("sky.ktx", m.background);
        assertEquals("wind", m.sound);
        assertEquals(0.7f, m.soundVolume, 0f);
        assertEquals(0.5f, m.modulate, 0f);
        assertTrue(m.visible);
        HomeEnvironmentLayers.Layer empty = HomeEnvironmentLayers.merge();
        assertEquals(1f, empty.modulate, 0f);
        assertEquals(1f, empty.soundVolume, 0f);
    }

    @Test public void guardianOverrideRule() {
        assertTrue(HomeEnvironmentLayers.guardianOverride(true, 0, false));
        assertFalse(HomeEnvironmentLayers.guardianOverride(true, 100, false));
        assertFalse(HomeEnvironmentLayers.guardianOverride(true, 0, true));
        assertFalse(HomeEnvironmentLayers.guardianOverride(false, 0, false));
    }

    @Test public void modulateStepsWithClampedDtOrJumps() {
        assertEquals(0.2f, HomeEnvironmentLayers.stepModulate(1f, 0.2f, 0f, 0.016f), 0f);
        // dt 1 s is clamped to 1/30 s: speed 3 moves 0.1.
        assertEquals(0.9f, HomeEnvironmentLayers.stepModulate(1f, 0f, 3f, 1f), 1e-6f);
        assertEquals(0.05f, HomeEnvironmentLayers.stepModulate(0.06f, HomeEnvironmentLayers.DIM, 3f, 1f), 0f);
    }

    @Test public void oldBackgroundStaysUntilTheNewOneLoads() {
        HomeEnvironmentLayers.Backgrounds b = new HomeEnvironmentLayers.Backgrounds();
        b.request("a.ktx");
        b.loaded("a.ktx");
        assertEquals("a.ktx", b.shown());
        b.request("b.ktx");
        assertEquals("a.ktx", b.shown());
        b.failed("b.ktx");
        assertEquals("a.ktx", b.shown());
        assertNull(b.loading());
        b.request("c.ktx");
        b.loaded("stale.ktx");
        assertEquals("a.ktx", b.shown());
        b.loaded("c.ktx");
        assertEquals("c.ktx", b.shown());
    }
}
