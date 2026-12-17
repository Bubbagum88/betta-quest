package io.github.bubbagum88.questshell.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LibraryPrefsTest {
    @Test
    public void savedWinsThenDefaultThenFallback() {
        assertEquals("A_TO_Z", LibraryPrefs.resolve("A_TO_Z", "RECENT", "RECENT"));
        assertEquals("Z_TO_A", LibraryPrefs.resolve(null, "Z_TO_A", "RECENT"));
        assertEquals("RECENT", LibraryPrefs.resolve(null, null, "RECENT"));
    }
}
