package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;

import org.junit.Test;

public class ScreenGrabTest {
    private static Calendar at(int y, int mo, int d, int h, int mi, int s) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo - 1, d, h, mi, s);
        return c;
    }

    @Test public void photoGoesWhereRecentReads() {
        assertEquals("/sdcard/Oculus/Screenshots/Betta_20261216-090507.png",
                ScreenGrab.photoPath(at(2026, 12, 16, 9, 5, 7)));
    }

    @Test public void videoGoesWhereRecentReads() {
        assertEquals("/sdcard/Oculus/VideoShots/Betta_20260101-235959.mp4",
                ScreenGrab.videoPath(at(2026, 1, 1, 23, 59, 59)));
    }

    @Test public void recognisesOnlyItsOwnVideos() {
        assertTrue(ScreenGrab.isBettaVideo("Betta_20261216-090507.mp4"));
        assertFalse(ScreenGrab.isBettaVideo("com.oculus.vrshell-20261216-090507.mp4"));
        assertFalse(ScreenGrab.isBettaVideo("Betta_20261216-090507.png"));
        assertFalse(ScreenGrab.isBettaVideo("../Betta_20261216-090507.mp4"));
        assertFalse(ScreenGrab.isBettaVideo(null));
    }
}
