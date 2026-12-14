package io.github.bubbagum88.questshell.contextmenu;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.ContextMenuHub;
import io.github.bubbagum88.questshell.core.Pins;
import io.github.bubbagum88.questshell.core.R;
import io.github.bubbagum88.questshell.core.Recents;
import io.github.bubbagum88.questshell.core.RoundedIconView;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.VrButtons;
import io.github.bubbagum88.questshell.core.VrDepth;

import java.util.List;

/** Floating 3D context menu panel. */
public final class ContextMenuFeature implements ShellFeature {
    private ShellHost host;
    private Context context;
    private ScrollView scroll;
    private LinearLayout itemsBox;
    private RoundedIconView iconView;
    private TextView titleView;
    private TextView subtitleView;
    private boolean renaming;
    private boolean watching;
    private final Runnable redraw = this::draw;

    @Override public String title() { return ""; }
    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        this.context = parent.getContext();
        float d = context.getResources().getDisplayMetrics().density;

        parent.setPadding(0, 0, 0, 0);
        parent.setBackgroundColor(Color.TRANSPARENT);
        parent.getRootView().setBackgroundColor(Color.TRANSPARENT);

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.vr_dock_bg);
        int pad = Math.round(16 * d);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout headerRow = new LinearLayout(context);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, Math.round(12 * d));
        VrDepth.set(headerRow, new VrDepth.Depth(1f, 1f, 1f));

        iconView = new RoundedIconView(context);
        int iconSize = Math.round(42 * d);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconLp.rightMargin = Math.round(12 * d);
        headerRow.addView(iconView, iconLp);

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titleView = new TextView(context);
        titleView.setTextColor(context.getColor(R.color.vr_text_primary));
        titleView.setTextSize(17);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(titleView);

        subtitleView = new TextView(context);
        subtitleView.setTextColor(context.getColor(R.color.vr_text_secondary));
        subtitleView.setTextSize(12);
        subtitleView.setMaxLines(1);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(subtitleView);

        headerRow.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(headerRow);

        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        itemsBox = new LinearLayout(context);
        itemsBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(itemsBox);
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button closeBtn = VrButtons.make(context, "Close", VrButtons.Style.PILL, v -> close());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = Math.round(10 * d);
        card.addView(closeBtn, closeLp);

        draw();
        return card;
    }

    @Override
    public void onShow() {
        if (!watching) {
            watching = true;
            ContextMenuHub.watch(redraw);
        }
        renaming = false;
        draw();
    }

    @Override
    public void onHide() {
        watching = false;
        ContextMenuHub.unwatch(redraw);
    }

    @Override
    public void onCommand(String command) {
        if ("foreground".equals(command) || (command != null && command.startsWith("foreground "))) {
            renaming = false;
            draw();
        }
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    private void draw() {
        if (itemsBox == null || host == null) return;
        itemsBox.removeAllViews();
        if (scroll != null) scroll.scrollTo(0, 0);

        ContextMenuHub.Menu menu = ContextMenuHub.current();
        if (menu == null) {
            iconView.setVisibility(View.GONE);
            titleView.setText("Menu");
            subtitleView.setVisibility(View.GONE);
            return;
        }

        if (menu.icon != null) {
            iconView.setVisibility(View.VISIBLE);
            iconView.setImageDrawable(menu.icon);
        } else {
            iconView.setVisibility(View.GONE);
        }
        titleView.setText(menu.title != null ? menu.title : "");
        if (menu.subtitle != null && !menu.subtitle.isEmpty()) {
            subtitleView.setVisibility(View.VISIBLE);
            subtitleView.setText(menu.subtitle);
        } else {
            subtitleView.setVisibility(View.GONE);
        }

        if (menu.app != null) {
            if (renaming) drawRename(menu.app);
            else drawAppItems(menu.app);
            return;
        }

        for (ContextMenuHub.Item item : menu.items) {
            addMenuButton(item.label, item.style, () -> {
                if (item.action != null) item.action.run();
                if (item.closeOnClick) close();
            });
        }
    }

    private void drawAppItems(AppEntry app) {
        Pins pins = host.pins();
        Recents recents = host.recents();
        List<String> pinList = pins.list();
        int pinIdx = pinList.indexOf(app.packageName);
        boolean pinned = pinIdx >= 0;

        addMenuButton("Open", VrButtons.Style.PRIMARY, () -> {
            host.launch(app);
            close();
        });
        addMenuButton(pinned ? "Unpin from dock" : "Pin to dock", VrButtons.Style.SECONDARY, () -> {
            if (pinned) pins.remove(app.packageName);
            else pins.add(app.packageName);
            host.refresh();
            close();
        });
        if (pinned) {
            if (pinIdx > 0) {
                addMenuButton("Move left", VrButtons.Style.SECONDARY, () -> {
                    pins.move(app.packageName, -1);
                    host.refresh();
                    draw();
                });
            }
            if (pinIdx < pinList.size() - 1) {
                addMenuButton("Move right", VrButtons.Style.SECONDARY, () -> {
                    pins.move(app.packageName, 1);
                    host.refresh();
                    draw();
                });
            }
        }
        if (recents.contains(app.packageName)) {
            addMenuButton("Remove from recents", VrButtons.Style.SECONDARY, () -> {
                recents.remove(app.packageName);
                host.refresh();
                close();
            });
        }
        addMenuButton("Rename", VrButtons.Style.SECONDARY, () -> {
            renaming = true;
            draw();
        });
        addMenuButton(app.hidden ? "Unhide" : "Hide", VrButtons.Style.SECONDARY, () -> {
            app.hidden = !app.hidden;
            host.custom().setHidden(app.packageName, app.hidden);
            host.refresh();
            close();
        });
        addMenuButton("App info", VrButtons.Style.SECONDARY, () -> {
            host.startSystemActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", app.packageName, null)));
            close();
        });
        if (!app.system) {
            addMenuButton("Uninstall", VrButtons.Style.DANGER, () -> {
                host.startSystemActivity(new Intent(Intent.ACTION_DELETE,
                        Uri.fromParts("package", app.packageName, null)));
                close();
            });
        }
    }

    private void drawRename(AppEntry app) {
        float d = context.getResources().getDisplayMetrics().density;
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setText(app.label);
        input.setSelection(app.label.length());
        input.setHint(app.realLabel);
        input.setTextColor(context.getColor(R.color.vr_text_primary));
        input.setHintTextColor(context.getColor(R.color.vr_text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(10 * d);
        itemsBox.addView(input, lp);

        addMenuButton("Save name", VrButtons.Style.PRIMARY, () -> applyRename(app, input.getText().toString()));
        addMenuButton("Use original name", VrButtons.Style.SECONDARY, () -> applyRename(app, null));
        addMenuButton("Back", VrButtons.Style.SECONDARY, () -> {
            renaming = false;
            draw();
        });
    }

    private void applyRename(AppEntry app, String name) {
        host.custom().rename(app.packageName, name);
        host.custom().apply(app);
        host.refresh();
        renaming = false;
        close();
    }

    private void addMenuButton(String label, VrButtons.Style style, Runnable onClick) {
        float d = context.getResources().getDisplayMetrics().density;
        Button b = VrButtons.make(context, label, style, v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(8 * d);
        itemsBox.addView(b, lp);
    }

    private void close() {
        renaming = false;
        ContextMenuHub.clear();
        host.sendCommand("quitAndHide");
    }
}
