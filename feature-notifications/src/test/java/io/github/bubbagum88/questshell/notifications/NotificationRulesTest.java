package io.github.bubbagum88.questshell.notifications;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class NotificationRulesTest {
    static Note note(String key, String pkg, String title, String text, String category, int importance, long time) {
        return new Note(key, pkg, pkg, title, text, category, null, importance, time, true);
    }

    @Test
    public void listedNeedsTitleOrTextAndIsNotTheOverlayNotice() {
        assertTrue(NotificationRules.listed(note("a", "p", "Hi", null, null, 3, 1)));
        assertTrue(NotificationRules.listed(note("a", "p", null, "body", null, 3, 1)));
        assertFalse(NotificationRules.listed(note("a", "p", " ", "", null, 3, 1)));
        Note overlay = new Note("a", "android", null, "App is over other apps", null, null,
                NotificationRules.ALERT_WINDOW_CHANNEL + " - com.x", 2, 1, false);
        assertFalse(NotificationRules.listed(overlay));
    }

    @Test
    public void toastsOnlyAboveDefaultImportanceAndNotRecommendations() {
        assertFalse(NotificationRules.wantsToast(note("a", "p", "Hi", null, null, 3, 1)));
        assertTrue(NotificationRules.wantsToast(note("a", "p", "Hi", null, null, 4, 1)));
        assertFalse(NotificationRules.wantsToast(note("a", "p", "Hi", null, "recommendation", 4, 1)));
        assertFalse(NotificationRules.wantsToast(note("a", "p", "", "", null, 4, 1)));
    }

    @Test
    public void userSwitchesAndDoNotDisturbBlockToasts() {
        Note n = note("a", "p", "Hi", null, null, 4, 1);
        assertNull(NotificationRules.toastBlocked(n, false, true, false, false));
        assertEquals("do not disturb", NotificationRules.toastBlocked(n, true, true, false, false));
        assertEquals("toasts off", NotificationRules.toastBlocked(n, false, false, false, false));
        assertEquals("app muted", NotificationRules.toastBlocked(n, false, true, true, false));
        assertEquals("already toasted", NotificationRules.toastBlocked(n, false, true, false, true));
    }

    @Test
    public void groupedNewestFirstByAppWithFilter() {
        List<Note> notes = Arrays.asList(
                note("1", "mail", "old mail", null, null, 3, 10),
                note("2", "chat", "chat", null, null, 3, 20),
                note("3", "mail", "new mail", null, null, 3, 30),
                note("4", "chat", "", "", null, 3, 40));   // not listed
        List<NotificationRules.Group> groups = NotificationRules.grouped(notes, null);
        assertEquals(2, groups.size());
        assertEquals("mail", groups.get(0).packageName);
        assertEquals("3", groups.get(0).notes.get(0).key);
        assertEquals("1", groups.get(0).notes.get(1).key);
        assertEquals(1, groups.get(1).notes.size());
        assertEquals(1, NotificationRules.grouped(notes, "chat").size());
        assertEquals(3, NotificationRules.count(notes));
    }
}
