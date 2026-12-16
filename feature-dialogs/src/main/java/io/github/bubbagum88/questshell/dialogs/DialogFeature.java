package io.github.bubbagum88.questshell.dialogs;

import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.SystemDialogCatalog;
import io.github.bubbagum88.questshell.core.VrButtons;

import java.util.ArrayList;
import java.util.List;

/** System dialog host for AndroidDialogPanelService. */
public final class DialogFeature implements ShellFeature {
    private static final String TAG = "Betta/Dialog";
    /** The v50 system dialog's button height and gap (its layout). */
    private static final int BUTTON_HEIGHT_DP = 40, BUTTON_GAP_DP = 12;

    private ShellHost host;
    private Context context;
    private TextView titleView;
    private TextView bodyView;
    private TextView highlightView;
    private TextView infoView;
    private LinearLayout controls;
    private LinearLayout buttons;
    /** Header slots for the back and icon buttons, and the full-width tertiary row. */
    private ViewGroup headerStart, headerEnd, tertiary;

    private String currentDialogId;
    private String currentDialogHost;
    private boolean checkboxSelected;
    private final List<String> switchSelection = new ArrayList<>();
    private final List<String> listSelection = new ArrayList<>();
    private final List<Button> selectionGatedButtons = new ArrayList<>();
    private android.widget.ScrollView scrollView;
    private final List<Button> scrollGatedButtons = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Runnable pendingAutoAction;

    @Override public String title() { return ""; }
    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        this.context = parent.getContext();
        parent.setPadding(0, 0, 0, 0);
        parent.setBackgroundColor(Color.TRANSPARENT);
        parent.getRootView().setBackgroundColor(Color.TRANSPARENT);

        View root = LayoutInflater.from(context).inflate(R.layout.dialog_view, parent, false);
        titleView = root.findViewById(R.id.dialog_title);
        bodyView = root.findViewById(R.id.dialog_body);
        highlightView = root.findViewById(R.id.dialog_highlight);
        infoView = root.findViewById(R.id.dialog_info);
        controls = root.findViewById(R.id.dialog_controls);
        buttons = root.findViewById(R.id.dialog_buttons);
        headerStart = root.findViewById(R.id.dialog_header_start);
        headerEnd = root.findViewById(R.id.dialog_header_end);
        tertiary = root.findViewById(R.id.dialog_tertiary);
        scrollView = root.findViewById(R.id.dialog_scroll);
        return root;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public void onHide() {
        cancelAutoAction();
    }

    @Override
    public void onCommand(String command) {
        if (command == null || titleView == null) return;
        if ("dialogHide".equals(command) || command.startsWith("dialogHide ")) {
            cancelAutoAction();
            currentDialogId = null;
            currentDialogHost = null;
            return;
        }
        if (!command.startsWith("dialogShow ")) return;

        // Format: dialogShow <host> <hostPackage> <hostService> <json>
        String[] parts = command.split(" ", 5);
        if (parts.length < 5) {
            Log.e(TAG, "Malformed dialogShow command: " + command);
            showError();
            return;
        }

        String dialogHost = parts[1];
        String json = parts[4];
        try {
            JSONObject obj = new JSONObject(json);
            String dialogId = obj.getString("dialogId");
            String type = obj.getString("type");

            if (SystemDialogCatalog.isDropped(dialogId)) {
                sendResult(dialogId, dialogHost, SystemDialogCatalog.DROPPED_ACTION, true);
                return;
            }

            currentDialogId = dialogId;
            currentDialogHost = dialogHost;
            checkboxSelected = false;
            switchSelection.clear();
            listSelection.clear();
            cancelAutoAction();

            if ("common".equals(type)) {
                renderCommon(dialogId, dialogHost);
            } else if ("custom".equals(type)) {
                renderCustom(obj, dialogId, dialogHost);
            } else {
                throw new JSONException("Unknown dialog type: " + type);
            }
        } catch (JSONException e) {
            Log.e(TAG, "Failed to parse dialogShow JSON: " + json, e);
            showError();
        }
    }

    private void renderCustom(JSONObject obj, String dialogId, String dialogHost) throws JSONException {
        controls.removeAllViews();
        clearButtons();
        selectionGatedButtons.clear();
        scrollGatedButtons.clear();

        titleView.setText(optStr(obj, "title"));
        String body = optStr(obj, "body");
        bodyView.setText(body.isEmpty() ? "" : Html.fromHtml(body, Html.FROM_HTML_MODE_COMPACT));
        bodyView.setVisibility(body.isEmpty() ? View.GONE : View.VISIBLE);

        JSONObject highlightObj = obj.optJSONObject("highlightedText");
        String highlight = optStr(highlightObj, "text");
        highlightView.setText(highlight);
        highlightView.setVisibility(highlight.isEmpty() ? View.GONE : View.VISIBLE);

        JSONObject info = obj.optJSONObject("informationBox");
        String infoText = optStr(info, "text");
        infoView.setText(infoText);
        infoView.setVisibility(infoText.isEmpty() ? View.GONE : View.VISIBLE);

        JSONObject progress = obj.optJSONObject("progressIndicator");
        if (progress != null) {
            String pType = progress.getString("type");
            if ("bar".equals(pType)) {
                ProgressBar bar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                bar.setProgress((int) Math.round(progress.getDouble("progress") * 100));
                controls.addView(bar);
            } else {
                controls.addView(new ProgressBar(context));
            }
        }

        JSONObject checkbox = obj.optJSONObject("checkbox");
        if (checkbox != null) {
            CheckBox cb = new CheckBox(context);
            cb.setText(checkbox.getString("checkboxText"));
            cb.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
            boolean checked = checkbox.optBoolean("checkboxChecked", false);
            checkboxSelected = checked;
            cb.setChecked(checked);
            boolean sendChange = checkbox.optBoolean("sendCheckboxCheckedChangeAction", false);
            cb.setOnCheckedChangeListener((b, isChecked) -> {
                checkboxSelected = isChecked;
                if (sendChange) sendResult(dialogId, dialogHost, "checkboxCheckedChangeAction", false);
            });
            controls.addView(cb);
        }

        JSONArray switches = obj.optJSONArray("switchList");
        if (switches != null) {
            for (int i = 0; i < switches.length(); i++) {
                JSONObject swObj = switches.getJSONObject(i);
                String swId = swObj.getString("switchId");
                boolean checked = swObj.optBoolean("switchChecked", false);
                if (checked && !switchSelection.contains(swId)) switchSelection.add(swId);
                String swLabel = optStr(swObj, "switchLabel");
                String swSub = optStr(swObj, "switchText");
                String swDisplay = swSub.isEmpty() ? swLabel : swLabel + "\n" + swSub;

                Switch sw = new Switch(context);
                sw.setText(swDisplay);
                sw.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
                sw.setChecked(checked);
                boolean sendChange = swObj.optBoolean("sendSwitchCheckedChangeAction", false);
                sw.setOnCheckedChangeListener((b, isChecked) -> {
                    if (isChecked) {
                        if (!switchSelection.contains(swId)) switchSelection.add(swId);
                    } else {
                        switchSelection.remove(swId);
                    }
                    if (sendChange) sendResult(dialogId, dialogHost, "switchCheckedChangeAction", false);
                });
                controls.addView(sw);
            }
        }

        JSONObject list = obj.optJSONObject("list");
        if (list != null) {
            renderList(list, dialogId, dialogHost);
        }

        JSONObject backBtn = obj.optJSONObject("backButton");
        if (backBtn != null) {
            String backAction = backBtn.getString("action");
            boolean backAutoClose = backBtn.optBoolean("autoClose", true);
            Button b = VrButtons.make(context, "\u2190", VrButtons.Style.SECONDARY,
                    v -> sendResult(dialogId, dialogHost, backAction, backAutoClose));
            b.setContentDescription(context.getString(R.string.dialog_back));
            b.setPadding(0, 0, 0, 0);
            b.setMinHeight(0); b.setMinimumHeight(0);
            headerStart.addView(b, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        addButton(obj.optJSONObject("tertiaryButton"), VrButtons.Style.SECONDARY, dialogId, dialogHost, tertiary);
        addButton(obj.optJSONObject("secondaryButton"), VrButtons.Style.SECONDARY, dialogId, dialogHost, buttons);
        addButton(obj.optJSONObject("primaryButton"), VrButtons.Style.PRIMARY, dialogId, dialogHost, buttons);

        JSONObject iconBtn = obj.optJSONObject("iconButton");
        if (iconBtn != null) {
            String iconAction = iconBtn.getString("action");
            boolean iconAutoClose = iconBtn.optBoolean("autoClose", true);
            String iconName = iconBtn.getString("icon");
            // A 36 dp round button holds a glyph, not a word (stock draws an icon there).
            String iconLabel = "settings".equals(iconName) ? context.getString(R.string.dialog_icon_settings)
                    : context.getString(R.string.dialog_icon_info);
            Button b = VrButtons.make(context, "settings".equals(iconName) ? "\u2699" : "i",
                    VrButtons.Style.SECONDARY, v -> sendResult(dialogId, dialogHost, iconAction, iconAutoClose));
            b.setContentDescription(iconLabel);
            b.setPadding(0, 0, 0, 0);
            b.setMinHeight(0); b.setMinimumHeight(0);
            headerEnd.addView(b, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        layoutButtons();
        if (!scrollGatedButtons.isEmpty() && scrollView != null) {
            scrollView.setOnScrollChangeListener((v, sx, sy, osx, osy) -> updateScrollGatedButtons());
            scrollView.post(this::updateScrollGatedButtons);
        }

        JSONObject auto = obj.optJSONObject("autoAction");
        if (auto != null) {
            String autoAct = auto.getString("action");
            long delay = auto.optLong("delay", 0);
            pendingAutoAction = () -> sendResult(dialogId, dialogHost, autoAct, true);
            main.postDelayed(pendingAutoAction, delay);
        }
    }

    private void renderList(JSONObject list, String dialogId, String dialogHost) throws JSONException {
        JSONObject listTitleObj = list.optJSONObject("title");
        if (listTitleObj != null) {
            String listTitle = listTitleObj.getString("text");
            if (!listTitle.isEmpty()) {
                TextView tv = new TextView(context);
                tv.setText(listTitle);
                tv.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
                controls.addView(tv);
            }
            if (listTitleObj.optBoolean("showProgressIndicator", false)) {
                controls.addView(new ProgressBar(context));
            }
        }
        String listType = list.optString("type", "noSelect");
        JSONArray items = list.getJSONArray("items");
        boolean sendChange = list.optBoolean("sendSelectionChangeAction", false);

        if ("singleSelect".equals(listType) || "radio".equals(listType)) {
            RadioGroup group = new RadioGroup(context);
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                String id = item.getString("id");
                RadioButton rb = new RadioButton(context);
                String title = item.getString("titleText");
                String itemBody = optStr(item, "bodyText");
                rb.setText(itemBody.isEmpty() ? title : title + "\n" + itemBody);
                rb.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
                rb.setTag(id);
                if (item.optBoolean("preselected", false)) {
                    listSelection.clear();
                    listSelection.add(id);
                    rb.setChecked(true);
                }
                group.addView(rb);
            }
            group.setOnCheckedChangeListener((g, checkedId) -> {
                View checked = g.findViewById(checkedId);
                if (checked != null && checked.getTag() != null) {
                    listSelection.clear();
                    listSelection.add(String.valueOf(checked.getTag()));
                    updateSelectionGatedButtons();
                    if (sendChange) sendResult(dialogId, dialogHost, "listSelectionChange", false);
                }
            });
            controls.addView(group);
        } else {
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.getJSONObject(i);
                String id = item.getString("id");
                String title = item.getString("titleText");
                String itemBody = optStr(item, "bodyText");
                String label = itemBody.isEmpty() ? title : title + "\n" + itemBody;
                if ("multiSelect".equals(listType)) {
                    CheckBox cb = new CheckBox(context);
                    cb.setText(label);
                    cb.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
                    boolean pre = item.optBoolean("preselected", false);
                    if (pre) listSelection.add(id);
                    cb.setChecked(pre);
                    cb.setOnCheckedChangeListener((b, isChecked) -> {
                        if (isChecked) {
                            if (!listSelection.contains(id)) listSelection.add(id);
                        } else {
                            listSelection.remove(id);
                        }
                        updateSelectionGatedButtons();
                        if (sendChange) sendResult(dialogId, dialogHost, "listSelectionChange", false);
                    });
                    controls.addView(cb);
                } else {
                    TextView tv = new TextView(context);
                    tv.setText(label);
                    tv.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
                    controls.addView(tv);
                }
            }
        }
    }

    private void renderCommon(String dialogId, String dialogHost) {
        controls.removeAllViews();
        clearButtons();
        highlightView.setVisibility(View.GONE);
        infoView.setVisibility(View.GONE);
        bodyView.setVisibility(View.VISIBLE);

        String name = dialogId.startsWith(SystemDialogCatalog.COMMON_PREFIX)
                ? dialogId.substring(SystemDialogCatalog.COMMON_PREFIX.length())
                : dialogId;

        int posLabel = R.string.dialog_ok;
        String posAction = "continue";
        int negLabel = R.string.dialog_cancel;
        String negAction = "cancel";
        boolean twoButtons = true;

        switch (name) {
            case "app_launch_blocked_controller_required":
                titleView.setText(R.string.dialog_controller_required_title);
                bodyView.setText(R.string.dialog_controller_required_body);
                break;
            case "app_launch_blocked_hands_required":
                titleView.setText(R.string.dialog_hands_required_title);
                bodyView.setText(R.string.dialog_hands_required_body);
                break;
            case "app_download_failure_low_storage":
                titleView.setText(R.string.dialog_low_storage_title);
                bodyView.setText(R.string.dialog_low_storage_body);
                posLabel = R.string.dialog_close;
                posAction = "close";
                twoButtons = false;
                break;
            case "oculus_link_available":
                titleView.setText(R.string.dialog_link_available_title);
                bodyView.setText(R.string.dialog_link_available_body);
                break;
            case "oculus_link_disconnected":
                titleView.setText(R.string.dialog_link_disconnected_title);
                bodyView.setText(R.string.dialog_link_disconnected_body);
                posLabel = R.string.dialog_close;
                posAction = "close";
                twoButtons = false;
                break;
            case "local_stream_privacy_check":
                titleView.setText(R.string.dialog_cast_privacy_title);
                bodyView.setText(R.string.dialog_cast_privacy_body);
                posLabel = R.string.dialog_allow;
                negLabel = R.string.dialog_deny;
                break;
            case "local_stream_start":
                titleView.setText(R.string.dialog_cast_start_title);
                bodyView.setText(R.string.dialog_cast_start_body);
                break;
            case "local_stream_stop":
                titleView.setText(R.string.dialog_cast_stop_title);
                bodyView.setText(R.string.dialog_cast_stop_body);
                break;
            case "local_stream_to_browser":
                titleView.setText(R.string.dialog_cast_browser_title);
                bodyView.setText(R.string.dialog_cast_browser_body);
                break;
            case "file_picker":
            case "re_auth":
            case "launch_check_app_locked_re_auth":
            case "set_remove_lock_mechanism":
                titleView.setText(R.string.dialog_unavailable_title);
                bodyView.setText(context.getString(R.string.dialog_unavailable_body, name));
                posLabel = R.string.dialog_cancel;
                posAction = "cancel";
                twoButtons = false;
                break;
            default:
                Log.w(TAG, "Unhandled common dialog: " + dialogId);
                titleView.setText(R.string.dialog_unknown_title);
                bodyView.setText(context.getString(R.string.dialog_unknown_body, dialogId));
                posLabel = R.string.dialog_cancel;
                posAction = "cancel";
                twoButtons = false;
                break;
        }

        if (twoButtons) {
            Button cancel = VrButtons.make(context, context.getString(negLabel),
                    VrButtons.Style.SECONDARY, v -> sendResult(dialogId, dialogHost, negAction, true));
            buttons.addView(cancel);
        }
        String finalAction = posAction;
        buttons.addView(VrButtons.make(context, context.getString(posLabel),
                VrButtons.Style.PRIMARY, v -> sendResult(dialogId, dialogHost, finalAction, true)));
        layoutButtons();
    }

    private void showError() {
        controls.removeAllViews();
        clearButtons();
        highlightView.setVisibility(View.GONE);
        infoView.setVisibility(View.GONE);
        titleView.setText(R.string.dialog_error_title);
        bodyView.setVisibility(View.VISIBLE);
        bodyView.setText(context.getString(R.string.dialog_error_body));
        buttons.addView(VrButtons.make(context, context.getString(R.string.dialog_close),
                VrButtons.Style.DANGER, v -> host.sendCommand("quitAndHide")));
        layoutButtons();
    }

    private void addButton(JSONObject btn, VrButtons.Style defaultStyle,
                           String dialogId, String dialogHost, ViewGroup into) throws JSONException {
        if (btn == null) return;
        String text = btn.getString("text");
        String action = btn.getString("action");
        boolean autoClose = btn.optBoolean("autoClose", true);
        boolean disabled = btn.optBoolean("disabled", false);
        String styleName = btn.optString("style", "");
        VrButtons.Style style = "danger".equals(styleName) ? VrButtons.Style.DANGER
                : "secondary".equals(styleName) ? VrButtons.Style.SECONDARY
                : "primary".equals(styleName) ? VrButtons.Style.PRIMARY
                : defaultStyle;

        Button view = VrButtons.make(context, text, style, v -> {
            if (autoClose) cancelAutoAction();
            sendResult(dialogId, dialogHost, action, autoClose);
        });
        boolean needSelection = btn.optBoolean("disabledIfNoListItemSelected", false);
        boolean needScroll = btn.optBoolean("disabledUntilBodyScrolledToBottom", false);
        boolean canScroll = needScroll && scrollView != null && scrollView.canScrollVertically(1);
        view.setEnabled(!disabled && (!needSelection || !listSelection.isEmpty()) && !canScroll);
        if (!disabled && needSelection) selectionGatedButtons.add(view);
        if (!disabled && needScroll) scrollGatedButtons.add(view);
        into.addView(view);
    }

    private void clearButtons() {
        buttons.removeAllViews();
        headerStart.removeAllViews();
        headerEnd.removeAllViews();
        tertiary.removeAllViews();
    }

    /**
     * The v50 system dialog's button arrangement (read from its layout):
     * secondary and primary share one row in equal halves, 40 dp tall, 12 dp
     * apart (one button alone takes the whole row); the tertiary button takes
     * the full width below, 12 dp under the row.
     */
    private void layoutButtons() {
        float d = context.getResources().getDisplayMetrics().density;
        int h = Math.round(BUTTON_HEIGHT_DP * d), gap = Math.round(BUTTON_GAP_DP * d);
        int count = buttons.getChildCount();
        for (int i = 0; i < count; i++) {
            View b = buttons.getChildAt(i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, h, 1f);
            lp.leftMargin = i == 0 ? 0 : gap;
            b.setLayoutParams(lp);
            b.setMinimumHeight(0);
            if (b instanceof Button) ((Button) b).setMinHeight(0);
        }
        for (int i = 0; i < tertiary.getChildCount(); i++) {
            View b = tertiary.getChildAt(i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, h);
            lp.topMargin = gap;
            b.setLayoutParams(lp);
            b.setMinimumHeight(0);
            if (b instanceof Button) ((Button) b).setMinHeight(0);
        }
    }
    }

    private void updateSelectionGatedButtons() {
        boolean hasSelection = !listSelection.isEmpty();
        for (Button b : selectionGatedButtons) b.setEnabled(hasSelection);
    }

    private void updateScrollGatedButtons() {
        boolean atBottom = scrollView == null || !scrollView.canScrollVertically(1);
        for (Button b : scrollGatedButtons) b.setEnabled(atBottom);
    }

    private static String optStr(JSONObject obj, String key) {
        return obj == null || obj.isNull(key) ? "" : obj.optString(key, "");
    }

    private void sendResult(String dialogId, String dialogHost, String action, boolean autoClose) {
        try {
            JSONObject res = new JSONObject()
                    .put("dialogId", dialogId)
                    .put("dialogHost", dialogHost)
                    .put("action", action)
                    .put("autoClose", autoClose)
                    .put("checkboxSelected", checkboxSelected)
                    .put("switchSelection", new JSONArray(switchSelection))
                    .put("listSelection", new JSONArray(listSelection));
            host.sendCommand("systemDialogResult " + res.toString());
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to build systemDialogResult JSON", e);
        }
    }

    private void cancelAutoAction() {
        if (pendingAutoAction != null) {
            main.removeCallbacks(pendingAutoAction);
            pendingAutoAction = null;
        }
    }
}
