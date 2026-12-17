package io.github.bubbagum88.questshell.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The headset's Android users, read from {@code pm list users} (root), for
 * the profile panel's switch-user button. Stock shows that button only when
 * multi-user is on; Betta shows it when there is more than one user.
 */
final class Users {
    /** One line of {@code pm list users}: {@code UserInfo{id:name:flags} [running]}. */
    private static final Pattern LINE = Pattern.compile("UserInfo\\{(\\d+):([^:}]*)(?::[^}]*)?\\}(\\s+running)?");

    static final class User {
        final int id;
        final String name;
        final boolean running;

        User(int id, String name, boolean running) {
            this.id = id;
            this.name = name;
            this.running = running;
        }
    }

    private Users() {}

    static List<User> parse(String output) {
        List<User> out = new ArrayList<>();
        if (output == null) return out;
        Matcher m = LINE.matcher(output);
        while (m.find()) {
            String name = m.group(2).trim();
            int id = Integer.parseInt(m.group(1));
            out.add(new User(id, name.isEmpty() ? "User " + id : name, m.group(3) != null));
        }
        return out;
    }

    /** The users to offer: everyone but the current one. */
    static List<User> others(List<User> all, int current) {
        List<User> out = new ArrayList<>();
        for (User u : all) if (u.id != current) out.add(u);
        return out;
    }

    /** {@code am get-current-user} prints the id; -1 when it can't be read. */
    static int current(String output) {
        if (output == null) return -1;
        try {
            return Integer.parseInt(output.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
