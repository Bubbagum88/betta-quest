package io.github.bubbagum88.questshell.sharing;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;

import java.util.List;

/**
 * The Sharing panel (spec 22, account-free half): take a photo, start and
 * stop a video recording. Betta asks the headset's own Horizon media service
 * to do the capturing ({@link Captures}); the files land under
 * {@code /sdcard/Oculus} and show up in the Files panel (spec 22).
 *
 * <p>Dropped from the stock panel (spec 22, "our deliberate changes"): Meta's
 * cloud auto-sync and unsync, its share sheet, education tooltips, analytics.
 * A finished capture is shared from the Files panel through Android's own
 * share intent, not Meta's. Casting is left out for now: it runs through
 * Meta's separate camera/cast client ({@code com.oculus.metacam.client}),
 * whose protocol the decompile did not read — it is shown here as not yet
 * built rather than faked.
 *
 * <p>Not tried on a headset: whether Horizon's service takes a call from a
 * non-Meta caller, and the key its start call hands a result receiver under,
 * were not read (spec 22 headset checks). The recording id is read back
 * best-effort; if it never arrives, the stop call still fires without it.
 */
public final class SharingFeature implements ShellFeature {
    private Context context;
    private Button recordButton;
    // Static: a recording outlives the panel; reopening Sharing must still
    // show Stop, not start a second recording.
    private static boolean recording;
    private static String recordingUuid;
    // Same reason: a cast outlives the panel. Not read back from the service
    // (its cast-state binder is spec 54 section 2, not wired yet), so this is
    // what Betta last asked for.
    private static boolean casting;
    private Button castButton;

    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public String title() { return "Sharing"; }

    @Override public boolean fillsSpace() { return false; }

    // The stock panel's title and settings link are replaced by this panel's own control bar title.

    /**
     * The panel, arranged as the v50 sharing panel lays out its own
     * (quest1-DECOMP, SystemUX v50 sharing layout and dimens, read for sizes
     * and arrangement only; our own code, glyphs for art): 24 dp padding, the
     * bold centred title, a row of action tiles 84 dp tall and 16 dp apart
     * (cast, photo, video; stock's livestream tile is dropped, it is Meta's
     * account service), then "Recent" and a grid of the newest captures, 4
     * across and 2 down, each 176 x 138 dp with 16 dp gaps and 8 dp corners.
     */
    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        context = parent.getContext();
        float d = context.getResources().getDisplayMetrics().density;
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * d);
        column.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(context);
        title.setText("Sharing");
        title.setTextSize(14);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setGravity(android.view.Gravity.CENTER);
        title.setPadding(0, 0, 0, Math.round(20 * d));
        column.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout tiles = new LinearLayout(context);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        castButton = tile(tiles, "\u25AD", Captures.castLabel(casting), 0);
        castButton.setOnClickListener(v -> toggleCast());
        Button photo = tile(tiles, "\u25C9", "Photo", 16);
        photo.setOnClickListener(v -> photo());
        recordButton = tile(tiles, "\u25CF", Captures.recordLabel(recording), 16);
        recordButton.setOnClickListener(v -> toggleRecording());
        column.addView(tiles, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView recent = new TextView(context);
        recent.setText("Recent");
        recent.setTextSize(14);
        recent.setTypeface(recent.getTypeface(), android.graphics.Typeface.BOLD);
        recent.setPadding(0, Math.round(32 * d), 0, Math.round(4 * d));
        column.addView(recent);

        grid = new android.widget.GridLayout(context);
        grid.setColumnCount(GRID_COLUMNS);
        column.addView(grid);
        loadRecents();
        return column;
    }

    private static final int GRID_COLUMNS = 4, GRID_ROWS = 2;
    private android.widget.GridLayout grid;

    /** An action tile: a glyph over a label, sharing the row in equal parts, 84 dp tall. */
    private Button tile(LinearLayout row, String glyph, String label, int gapDp) {
        float d = context.getResources().getDisplayMetrics().density;
        Button b = io.github.bubbagum88.questshell.core.VrButtons.make(context, glyph + "\n" + label,
                io.github.bubbagum88.questshell.core.VrButtons.Style.SECONDARY, null);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(84 * d), 1f);
        lp.leftMargin = Math.round(gapDp * d);
        row.addView(b, lp);
        return b;
    }

    /** The newest captures, read off the main thread (MediaStore is slow), then drawn. */
    private void loadRecents() {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            List<RecentCaptures.Item> items = RecentCaptures.newest(app, GRID_COLUMNS * GRID_ROWS);
            main.post(() -> drawRecents(app, items));
        }, "betta-sharing-recents").start();
    }

    private void drawRecents(Context app, List<RecentCaptures.Item> items) {
        if (grid == null) return;
        grid.removeAllViews();
        float d = context.getResources().getDisplayMetrics().density;
        if (items.isEmpty()) {
            TextView none = note(grid, "No photos or videos yet. Captures appear here.");
            grid.addView(none);
            return;
        }
        int w = Math.round(176 * d), h = Math.round(138 * d), gap = Math.round(16 * d);
        for (RecentCaptures.Item item : items) {
            android.widget.ImageView thumb = new android.widget.ImageView(context);
            thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(8 * d);
            bg.setColor(0x33000000);
            thumb.setBackground(bg);
            thumb.setClipToOutline(true);
            thumb.setContentDescription(item.name);
            thumb.setOnClickListener(v -> open(item));
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = w;
            lp.height = h;
            lp.setMargins(0, 0, gap, gap);
            grid.addView(thumb, lp);
            new Thread(() -> {
                android.graphics.Bitmap bmp = RecentCaptures.thumbnail(app, item, w, h);
                if (bmp != null) main.post(() -> thumb.setImageBitmap(bmp));
            }, "betta-sharing-thumb").start();
        }
    }

    private void open(RecentCaptures.Item item) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(item.uri, item.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            toast("No app here opens " + item.name);
        }
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    private void photo() {
        if (!hasHorizon()) {
            grab("capture photo", answer -> toast("Photo saved"));
            return;
        }
        if (send(Captures.Command.PHOTO, null)) {
            toast("Photo taken");
        }
    }

    /**
     * Lineage (no Horizon): the photo and video tiles use Betta's root
     * helper's screen grab instead ({@code core.ScreenGrab}). It saves the
     * display as scanned out, both eyes side by side and lens-warped, which
     * is what isaac chose for now (a clean single-eye capture needs the
     * compositor, Monado). Android 10 ends a screen recording by itself at
     * three minutes.
     */
    private boolean hasHorizon() {
        try {
            context.getPackageManager().getPackageInfo(Captures.HORIZON_PACKAGE, 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private interface Done { void ok(String answer); }

    /** One helper request off the main thread; "ok" answers go to done, failures are toasted. */
    private void grab(String line, Done done) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            String answer = io.github.bubbagum88.questshell.core.Helper.request(app, line);
            main.post(() -> {
                if (answer == null) {
                    toast("Couldn't reach Betta's root helper");
                } else if (answer.startsWith("ok")) {
                    done.ok(answer);
                    loadRecents();
                } else {
                    toast("Capture failed: " + answer.substring(Math.min(4, answer.length())));
                }
            });
        }, "betta-sharing-grab").start();
    }

    private void toggleRecording() {
        if (!hasHorizon()) {
            boolean stopping = recording;
            recordButton.setEnabled(false);
            Context app = context.getApplicationContext();
            new Thread(() -> {
                // The action, then the real state on the same helper, so the
                // button follows screenrecord even when the action failed (a
                // recording that ended by itself at 3 minutes answers "not
                // recording" to stop).
                String[] answers = io.github.bubbagum88.questshell.core.Helper.requestAll(app,
                        stopping ? "capture video stop" : "capture video start", "get capture");
                main.post(() -> {
                    if (answers == null || answers[0] == null) {
                        toast("Couldn't reach Betta's root helper");
                    } else if (answers[0].startsWith("ok")) {
                        toast(stopping ? "Video saved" : "Recording (stops by itself after 3 minutes)");
                        if (stopping) loadRecents();
                    } else {
                        toast("Capture failed: " + answers[0].substring(Math.min(4, answers[0].length())));
                    }
                    if (answers != null && answers[1] != null && answers[1].startsWith("ok ")) {
                        recording = answers[1].endsWith("on");
                    }
                    if (recordButton != null) {
                        recordButton.setText(Captures.recordLabel(recording));
                        recordButton.setEnabled(true);
                    }
                });
            }, "betta-sharing-video").start();
            return;
        }
        if (!recording) {
            ResultReceiver receiver = new ResultReceiver(main) {
                @Override protected void onReceiveResult(int code, Bundle data) {
                    if (data != null && data.containsKey(Captures.EXTRA_RECORDING_UUID)) {
                        recordingUuid = data.getString(Captures.EXTRA_RECORDING_UUID);
                    }
                }
            };
            Intent start = intent(Captures.Command.START_VIDEO)
                    .putExtra(Captures.EXTRA_CAPTURE_ENTRY_POINT, Captures.ENTRY_POINT)
                    .putExtra("result_receiver", receiver);
            if (start(start)) {
                recording = true;
                recordButton.setText(Captures.recordLabel(true));
            }
        } else {
            Intent stop = intent(Captures.Command.STOP_VIDEO);
            if (recordingUuid != null) {
                stop.putExtra(Captures.EXTRA_RECORDING_UUID, recordingUuid);
            }
            if (!start(stop)) return;   // still recording: keep Stop
            recording = false;
            recordingUuid = null;
            recordButton.setText(Captures.recordLabel(false));
        }
    }

    private void toggleCast() {
        Captures.CastCommand command = casting ? Captures.CastCommand.STOP
                : Captures.CastCommand.START_BROWSER;
        Intent intent = new Intent()
                .setComponent(new ComponentName(Captures.HORIZON_PACKAGE, Captures.MEDIA_SERVICE))
                .putExtra(Captures.EXTRA_MESSAGE_TYPE, Captures.messageType(command));
        if (Captures.castsToBrowser(command)) intent.putExtra(Captures.EXTRA_CAST_TO_BROWSER, true);
        if (!start(intent)) return;
        casting = !casting;
        castButton.setText(Captures.castLabel(casting));
    }

    private Intent intent(Captures.Command command) {
        return new Intent(Captures.action(command))
                .setComponent(new ComponentName(Captures.HORIZON_PACKAGE, Captures.MEDIA_SERVICE));
    }

    private boolean send(Captures.Command command, Bundle extras) {
        Intent intent = intent(command);
        if (extras != null) intent.putExtras(extras);
        return start(intent);
    }

    private boolean start(Intent intent) {
        try {
            // startService answers null, not an exception, when the service
            // doesn't exist (Lineage has no Horizon): say so instead of
            // reporting a capture that never happened.
            if (context.startService(intent) == null) {
                toast("No capture service on this headset yet");
                return false;
            }
            return true;
        } catch (RuntimeException e) {
            toast("The headset's capture service didn't answer");
            return false;
        }
    }

    private void toast(String s) {
        Toast.makeText(context, s, Toast.LENGTH_SHORT).show();
    }

    private TextView note(ViewGroup parent, String s) {
        TextView v = new TextView(context);
        v.setText(s);
        v.setTextColor(0xFFBBBBBB);
        v.setTextSize(13);
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(10 * density);
        v.setPadding(pad, pad, pad, pad);
        return v;
    }
}
