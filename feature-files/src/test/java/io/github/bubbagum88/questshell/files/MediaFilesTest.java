package io.github.bubbagum88.questshell.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MediaFilesTest {

    @Test public void capturesAreUnderTheOculusFolders() {
        assertTrue(MediaFiles.isCapture("/sdcard/Oculus/Screenshots/shot.jpg"));
        assertTrue(MediaFiles.isCapture("/storage/emulated/0/Oculus/VideoShots/clip.mp4"));
        assertFalse(MediaFiles.isCapture("/sdcard/Download/other.jpg"));
        assertFalse(MediaFiles.isCapture(null));
    }

    @Test public void kindPrefersMimeType() {
        assertEquals(MediaFiles.Kind.PHOTO, MediaFiles.kind("/x/y.dat", "image/jpeg"));
        assertEquals(MediaFiles.Kind.VIDEO, MediaFiles.kind("/x/y.dat", "video/mp4"));
    }

    @Test public void kindFallsBackToTheFolder() {
        assertEquals(MediaFiles.Kind.PHOTO, MediaFiles.kind("/sdcard/Oculus/Screenshots/s.jpg", null));
        assertEquals(MediaFiles.Kind.VIDEO, MediaFiles.kind("/sdcard/Oculus/VideoShots/v.mp4", null));
    }

    @Test public void kindIsOtherWhenNothingSaysPhotoOrVideo() {
        assertEquals(MediaFiles.Kind.OTHER, MediaFiles.kind("/sdcard/Download/f.bin", "application/octet-stream"));
        assertEquals(MediaFiles.Kind.OTHER, MediaFiles.kind(null, null));
    }

    @Test public void formatSizeBytesBelowAKilobyte() {
        assertEquals("0 B", MediaFiles.formatSize(0));
        assertEquals("900 B", MediaFiles.formatSize(900));
        assertEquals("1023 B", MediaFiles.formatSize(1023));
    }

    @Test public void formatSizeScalesUp() {
        assertEquals("1.0 KB", MediaFiles.formatSize(1024));
        assertEquals("1.5 KB", MediaFiles.formatSize(1536));
        assertEquals("1.0 MB", MediaFiles.formatSize(1024L * 1024));
        assertEquals("1.0 GB", MediaFiles.formatSize(1024L * 1024 * 1024));
    }

    @Test public void formatSizeNegativeIsBlank() {
        assertEquals("", MediaFiles.formatSize(-1));
    }
}
