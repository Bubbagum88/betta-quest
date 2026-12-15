package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;

import io.github.bubbagum88.questshell.core.Helper;

/**
 * A section drawn from a {@link SettingCatalogue.Group}: one switch or
 * drop-down per item. Opening it reads every item in one helper start; each
 * change sends one write, then reads again. All off the main thread.
 */
final class CatalogueSection implements SettingsSection {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final SettingCatalogue.Group group;

    CatalogueSection(SettingCatalogue.Group group) {
        this.group = group;
    }

    @Override public String title() { return group.title; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);
        refresh(context, box, null);
        return box;
    }

    private void refresh(Context context, LinearLayout box, String note) {
        box.removeAllViews();
        box.addView(Ui.text(context, "Reading..."));
        String[] reads = new String[group.items.size()];
        for (int i = 0; i < reads.length; i++) reads[i] = group.items.get(i).readCommand;
        new Thread(() -> {
            String[] answers = Helper.requestAll(context, reads);
            MAIN.post(() -> show(context, box, note, answers));
        }, "betta-settings").start();
    }

    private void show(Context context, LinearLayout box, String note, String[] answers) {
        box.removeAllViews();
        if (answers == null) {
            box.addView(Ui.text(context, "Betta's root helper didn't answer. It needs the system's root service (LineageOS image)."));
            return;
        }
        if (note != null) box.addView(Ui.text(context, note));
        for (int i = 0; i < group.items.size(); i++) {
            SettingItem item = group.items.get(i);
            String answer = answers[i];
            if (answer != null && answer.startsWith("err")) {
                box.addView(Ui.text(context, item.title + ": the helper said: " + answer));
                continue;
            }
            if (item.toggle) {
                box.addView(Ui.toggle(context, item.title, item.isOn(answer),
                        on -> change(context, box, item, on ? item.onValue() : item.offValue())));
            } else {
                box.addView(Ui.choice(context, item.title, item.options, item.selected(answer),
                        value -> change(context, box, item, value)));
            }
            String detail = item.detail(answer);
            if (!detail.isEmpty()) box.addView(Ui.text(context, detail));
            if (!item.note.isEmpty()) box.addView(Ui.text(context, item.note));
        }
    }

    private void change(Context context, LinearLayout box, SettingItem item, String value) {
        box.removeAllViews();
        box.addView(Ui.text(context, "Working..."));
        new Thread(() -> {
            String answer = Helper.request(context, item.writeCommand(value));
            String note = answer != null && answer.startsWith("ok") ? null
                    : item.title + ": " + (answer == null ? "the root helper didn't answer." : "the helper said: " + answer);
            MAIN.post(() -> refresh(context, box, note));
        }, "betta-settings").start();
    }
}
