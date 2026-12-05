package io.github.bubbagum88.questshell.profile;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ProfileTextTest {

    @Test public void normalizeTrimsAndHandlesNull() {
        assertEquals("", ProfileText.normalize(null));
        assertEquals("", ProfileText.normalize("   "));
        assertEquals("Isaac", ProfileText.normalize("  Isaac  "));
    }

    @Test public void normalizeCapsLength() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100; i++) sb.append('x');
        assertEquals(ProfileText.MAX_NAME, ProfileText.normalize(sb.toString()).length());
    }

    @Test public void displayNameUsesStoredWhenSet() {
        assertEquals("Isaac", ProfileText.displayName("Isaac", "You"));
        assertEquals("Isaac", ProfileText.displayName("  Isaac ", "You"));
    }

    @Test public void displayNameFallsBackWhenBlank() {
        assertEquals("You", ProfileText.displayName("", "You"));
        assertEquals("You", ProfileText.displayName(null, "You"));
        assertEquals("You", ProfileText.displayName("   ", "You"));
    }

    @Test public void displayNameDefaultsToYouWhenFallbackBlank() {
        assertEquals("You", ProfileText.displayName(null, null));
        assertEquals("You", ProfileText.displayName(null, "  "));
    }

    @Test public void initialIsFirstLetterUppercased() {
        assertEquals("I", ProfileText.initial("isaac"));
        assertEquals("Y", ProfileText.initial("You"));
    }

    @Test public void initialSkipsLeadingNonLetters() {
        assertEquals("A", ProfileText.initial("  @ astro"));
        assertEquals("7", ProfileText.initial("  7of9"));
    }

    @Test public void initialIsQuestionMarkWhenNoLetterOrDigit() {
        assertEquals("?", ProfileText.initial(""));
        assertEquals("?", ProfileText.initial("   "));
        assertEquals("?", ProfileText.initial(null));
        assertEquals("?", ProfileText.initial("!!!"));
    }
}
