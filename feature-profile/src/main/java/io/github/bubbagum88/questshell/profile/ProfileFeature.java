package io.github.bubbagum88.questshell.profile;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.MetaShell;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Storage;

import java.util.List;

/**
 * Betta's profile (spec 16), account-free: the local name the user sets, an
 * avatar drawn from its initial, and a shortcut to Meta's account and lock
 * settings — the one thing Betta doesn't reimplement, since the headset lock
 * lives in Meta's own Settings. No Meta account and no social: nothing here
 * is sent anywhere.
 *
 * <p>The name is kept in Betta's own prefs ({@link Storage} file "profile",
 * key "name"). A picture the user picks is a planned later addition.
 */
public final class ProfileFeature implements ShellFeature {
    private static final String PREFS = "profile";
    private static final String KEY_NAME = "name";
    private static final String FALLBACK = "You";

    private Context context;
    private TextView avatar;
    private TextView nameLabel;
    private EditText nameEdit;

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.PROFILE; }
    @Override public String title() { return "Profile"; }

    @Override public boolean fillsSpace() { return false; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        context = parent.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int gap = Math.round(16 * density);

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);

        // Identity: avatar + current name.
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        avatar = new TextView(context);
        int size = Math.round(56 * density);
        avatar.setGravity(Gravity.CENTER);
        avatar.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        avatar.setTextSize(22);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xFF3A6EA5);
        avatar.setBackground(circle);
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(size, size);
        avatarLp.rightMargin = gap;
        row.addView(avatar, avatarLp);

        nameLabel = new TextView(context);
        nameLabel.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        nameLabel.setTextSize(20);
        row.addView(nameLabel);
        column.addView(row);

        // Set the local name.
        LinearLayout edit = new LinearLayout(context);
        edit.setOrientation(LinearLayout.HORIZONTAL);
        edit.setGravity(Gravity.CENTER_VERTICAL);
        edit.setPadding(0, gap, 0, 0);
        nameEdit = new EditText(context);
        nameEdit.setHint("Your name on this headset");
        nameEdit.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        nameEdit.setHintTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_secondary));
        nameEdit.setSingleLine(true);
        edit.addView(nameEdit, new LinearLayout.LayoutParams(Math.round(240 * density),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Button save = new Button(context);
        save.setText("Save");
        save.setAllCaps(false);
        save.setOnClickListener(v -> saveName());
        edit.addView(save);
        column.addView(edit);

        // Account & lock settings: handed to Meta (spec 16 — the lock is Meta's).
        Button account = new Button(context);
        account.setText("Account & lock settings");
        account.setAllCaps(false);
        account.setOnClickListener(v -> {
            if (!MetaShell.open(context, "systemux://settings/accounts")) {
                Toast.makeText(context, "Account settings aren't available here", Toast.LENGTH_LONG).show();
            }
        });
        LinearLayout.LayoutParams accountLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        accountLp.topMargin = gap;
        column.addView(account, accountLp);

        showName();
        return column;
    }

    private void showName() {
        String stored = Storage.prefs(context, PREFS).getString(KEY_NAME, "");
        String shown = ProfileText.displayName(stored, FALLBACK);
        nameLabel.setText(shown);
        avatar.setText(ProfileText.initial(shown));
        nameEdit.setText(ProfileText.normalize(stored));
    }

    private void saveName() {
        String value = ProfileText.normalize(nameEdit.getText().toString());
        Storage.prefs(context, PREFS).edit().putString(KEY_NAME, value).apply();
        showName();
        Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show();
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}
}
