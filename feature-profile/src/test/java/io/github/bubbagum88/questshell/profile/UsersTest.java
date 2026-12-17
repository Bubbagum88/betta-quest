package io.github.bubbagum88.questshell.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class UsersTest {
    static final String TWO = "Users:\n\tUserInfo{0:Owner:c13} running\n\tUserInfo{10:Kid:410}\n";

    @Test
    public void parsesIdsNamesAndRunning() {
        List<Users.User> all = Users.parse(TWO);
        assertEquals(2, all.size());
        assertEquals(0, all.get(0).id);
        assertEquals("Owner", all.get(0).name);
        assertTrue(all.get(0).running);
        assertEquals(10, all.get(1).id);
        assertEquals("Kid", all.get(1).name);
        assertFalse(all.get(1).running);
    }

    @Test
    public void othersLeavesOutTheCurrentUser() {
        List<Users.User> others = Users.others(Users.parse(TWO), Users.current("0\n"));
        assertEquals(1, others.size());
        assertEquals(10, others.get(0).id);
    }

    @Test
    public void badInputGivesNothing() {
        assertTrue(Users.parse(null).isEmpty());
        assertTrue(Users.parse("Error: no root").isEmpty());
        assertEquals(-1, Users.current("nope"));
        assertEquals("User 11", Users.parse("UserInfo{11::0}").get(0).name);
    }
}
