package io.github.bubbagum88.questshell.profile;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputFilter;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.MetaShell;
import io.github.bubbagum88.questshell.core.Root;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Slot;
import io.github.bubbagum88.questshell.core.Storage;

import java.util.List;

/**
 * Betta's profile panel in the stock v50 arrangement (SystemUX profile
 * view and content layouts, read from the decomp), account-free:
 *
 * <ul>
 * <li>800 x 500. The right 340 is stock's avatar column; Betta draws the
 *     initial there (no avatar service).</li>
 * <li>Top left, 24 margins: a 120 picture (Betta: initial) and the name
 *     (24 sp). The action row sits 24 under stock's guideline at 229.</li>
 * <li>Top right, 16 down and 24 in: the switch-user button, shown when the
 *     headset has more than one Android user (stock: when multi-user is
 *     on).</li>
 * <li>Edit mode: a centred header 26 down, a 40 back button at 16/16, the
 *     primary Save button top right, a 404-wide field.</li>
 * </ul>
 *
 * The name stays in Betta's own prefs ({@link Storage} file "profile", key
 * "name"); nothing is sent anywhere. Follow, friends, bio, presence and
 * linked accounts are Meta account features and are dropped.
 */
public final class ProfileFeature implements ShellFeature {
    private static final String TAG = "Betta/Profile";
    private static final String PREFS = "profile";
    private static final String KEY_NAME = "name";
    private static final String FALLBACK = "You";
    /** Spec 59 colours. */
    static final int TEXT = 0xFFF1F4F7, SECONDARY = 0x99FFFFFF, ACCENT = 0xFF0064E0, CARD = 0x19FFFFFF,
            HOVER = 0x33FFFFFF, MENU = 0xFF0E161B, AVATAR = 0xFF344854, PICTURE = 0xFF3A6EA5;

    private Context context;
    private float density;
    private FrameLayout root;
    private View content, edit;
    private TextView picture, bigInitial, nameLabel, switchUser;
    private EditText nameEdit;
    private LinearLayout userMenu;

    @Override public Slot slot() { return Slot.PROFILE; }
    @Override public String title() { return "Profile"; }

    @Override public boolean fillsSpace() { return false; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        context = parent.getContext();
        density = context.getResources().getDisplayMetrics().density;
        root = new FrameLayout(context);

        // Right: stock's 340-wide avatar column.
        FrameLayout avatarColumn = new FrameLayout(context);
        bigInitial = circle(88);
        bigInitial.setBackground(oval(AVATAR));
        avatarColumn.addView(bigInitial, new FrameLayout.LayoutParams(dp(200), dp(200), Gravity.CENTER));
        root.addView(avatarColumn, new FrameLayout.LayoutParams(dp(340), ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END));

        content = buildContent();
        root.addView(content, new FrameLayout.LayoutParams(dp(460), ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.START));
        edit = buildEdit();
        edit.setVisibility(View.GONE);
        root.addView(edit, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        switchUser = pill("Switch user", false);
        switchUser.setVisibility(View.GONE);
        switchUser.setOnClickListener(v -> toggleUserMenu());
        FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40),
                Gravity.END | Gravity.TOP);
        sLp.topMargin = dp(16);
        sLp.rightMargin = dp(24);
        root.addView(switchUser, sLp);

        userMenu = new LinearLayout(context);
        userMenu.setOrientation(LinearLayout.VERTICAL);
        userMenu.setBackground(rounded(MENU, 16));
        userMenu.setPadding(dp(8), dp(8), dp(8), dp(8));
        userMenu.setVisibility(View.GONE);
        FrameLayout.LayoutParams mLp = new FrameLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.TOP);
        mLp.topMargin = dp(64);
        mLp.rightMargin = dp(24);
        root.addView(userMenu, mLp);

        showName();
        return root;
    }

    private View buildContent() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        picture = circle(48);
        picture.setBackground(oval(PICTURE));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(120), dp(120));
        pLp.setMargins(dp(24), dp(20), dp(12), dp(20));
        top.addView(picture, pLp);
        nameLabel = new TextView(context);
        nameLabel.setTextColor(TEXT);
        nameLabel.setTextSize(24);
        nameLabel.setTypeface(Typeface.DEFAULT_BOLD);
        nameLabel.setMaxLines(2);
        top.addView(nameLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(160));
        topLp.topMargin = dp(4);
        column.addView(top, topLp);

        // Stock's guideline is 229 down; the button row sits 24 under it.
        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView editName = pill("Edit name", true);
        editName.setOnClickListener(v -> setEditing(true));
        buttons.addView(editName, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        if (MetaShell.available(context)) {
            // Stock mode only: the headset lock and accounts are Meta's.
            TextView account = pill("Account settings", false);
            account.setOnClickListener(v -> MetaShell.open(context, "systemux://settings/accounts"));
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            aLp.leftMargin = dp(8);
            buttons.addView(account, aLp);
        }
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(229 + 24 - 164);
        bLp.leftMargin = dp(24 + 12);
        column.addView(buttons, bLp);
        return column;
    }

    private View buildEdit() {
        FrameLayout box = new FrameLayout(context);
        box.setClickable(true);

        TextView header = new TextView(context);
        header.setText("Edit name");
        header.setTextColor(TEXT);
        header.setTextSize(14);
        FrameLayout.LayoutParams hLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        hLp.topMargin = dp(26);
        box.addView(header, hLp);

        TextView back = new TextView(context);
        back.setText("\u2039");
        back.setTextColor(TEXT);
        back.setTextSize(22);
        back.setGravity(Gravity.CENTER);
        back.setBackground(states(CARD, 20));
        back.setOnClickListener(v -> setEditing(false));
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.START | Gravity.TOP);
        backLp.setMargins(dp(16), dp(16), 0, 0);
        box.addView(back, backLp);

        TextView save = pill("Save", true);
        save.setOnClickListener(v -> saveName());
        FrameLayout.LayoutParams saveLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40),
                Gravity.END | Gravity.TOP);
        saveLp.setMargins(0, dp(16), dp(24), 0);
        box.addView(save, saveLp);

        nameEdit = new EditText(context);
        nameEdit.setHint("Your name on this headset");
        nameEdit.setTextColor(TEXT);
        nameEdit.setHintTextColor(SECONDARY);
        nameEdit.setTextSize(14);
        nameEdit.setSingleLine(true);
        nameEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ProfileText.MAX_NAME)});
        nameEdit.setBackground(rounded(CARD, 16));
        nameEdit.setPadding(dp(16), 0, dp(16), 0);
        FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(dp(404), dp(48), Gravity.START | Gravity.TOP);
        eLp.setMargins(dp(24), dp(96), 0, 0);
        box.addView(nameEdit, eLp);
        return box;
    }

    @Override
    public void onShow() {
        setEditing(false);
        refreshUsers();
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    private void setEditing(boolean editing) {
        if (content == null) return;
        content.setVisibility(editing ? View.GONE : View.VISIBLE);
        edit.setVisibility(editing ? View.VISIBLE : View.GONE);
        if (switchUser != null && editing) switchUser.setVisibility(View.GONE);
        if (userMenu != null) userMenu.setVisibility(View.GONE);
        if (!editing) refreshUsers();
    }

    /** Reads the users as root off the main thread; shows the button for two or more. */
    private void refreshUsers() {
        final View view = root;
        if (view == null) return;
        new Thread(() -> {
            Root.Result list = Root.run("pm list users", 10);
            Root.Result cur = Root.run("am get-current-user", 10);
            final List<Users.User> others = list.ok()
                    ? Users.others(Users.parse(list.output), Users.current(cur.output)) : null;
            view.post(() -> showUsers(others));
        }, "profile-users").start();
    }

    private void showUsers(List<Users.User> others) {
        if (switchUser == null || edit.getVisibility() == View.VISIBLE) return;
        userMenu.removeAllViews();
        if (others == null || others.isEmpty()) {
            switchUser.setVisibility(View.GONE);
            return;
        }
        switchUser.setVisibility(View.VISIBLE);
        for (final Users.User u : others) {
            TextView item = new TextView(context);
            item.setText(u.name);
            item.setTextColor(TEXT);
            item.setTextSize(14);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(16), 0, dp(16), 0);
            item.setBackground(states(0x00000000, 12));
            item.setOnClickListener(v -> switchTo(u));
            userMenu.addView(item, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        }
    }

    private void toggleUserMenu() {
        userMenu.setVisibility(userMenu.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    }

    private void switchTo(Users.User u) {
        userMenu.setVisibility(View.GONE);
        final int id = u.id;
        new Thread(() -> {
            Root.Result r = Root.run("am switch-user " + id, 15);
            Log.i(TAG, "switch to user " + id + ": code " + r.code);
        }, "profile-switch").start();
    }

    private void showName() {
        String stored = Storage.prefs(context, PREFS).getString(KEY_NAME, "");
        String shown = ProfileText.displayName(stored, FALLBACK);
        nameLabel.setText(shown);
        String initial = ProfileText.initial(shown);
        picture.setText(initial);
        bigInitial.setText(initial);
        nameEdit.setText(ProfileText.normalize(stored));
    }

    private void saveName() {
        String value = ProfileText.normalize(nameEdit.getText().toString());
        Storage.prefs(context, PREFS).edit().putString(KEY_NAME, value).apply();
        showName();
        setEditing(false);
    }

    private TextView circle(int textSp) {
        TextView t = new TextView(context);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(TEXT);
        t.setTextSize(textSp);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Stock pill button: 40 tall, corner 20, accent or card fill. */
    private TextView pill(String label, boolean primary) {
        TextView b = new TextView(context);
        b.setText(label);
        b.setTextColor(TEXT);
        b.setTextSize(14);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setBackground(states(primary ? ACCENT : CARD, 20));
        b.setClickable(true);
        return b;
    }

    private Drawable states(int color, int radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new LayerDrawable(new Drawable[]{rounded(color, radiusDp), rounded(CARD, radiusDp)}));
        s.addState(new int[]{android.R.attr.state_hovered},
                new LayerDrawable(new Drawable[]{rounded(color, radiusDp), rounded(HOVER, radiusDp)}));
        s.addState(new int[]{}, rounded(color, radiusDp));
        return s;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private int dp(int v) { return Math.round(v * density); }
}
