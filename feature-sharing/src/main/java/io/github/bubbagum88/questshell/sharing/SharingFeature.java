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

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        context = parent.getContext();
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);

        Button photo = button(column, "Take photo");
        photo.setOnClickListener(v -> photo());

        recordButton = button(column, Captures.recordLabel(recording));
        recordButton.setOnClickListener(v -> toggleRecording());

        castButton = button(column, Captures.castLabel(casting));
        castButton.setOnClickListener(v -> toggleCast());

        column.addView(note(column,
                "Casting to a browser asks the headset's own cast service; it "
                        + "may refuse a request that is not from Meta's own app. "
                        + "Casting to a TV isn't built yet. Captures are saved "
                        + "to the headset and appear in Files."));
        return column;
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    private void photo() {
        if (send(Captures.Command.PHOTO, null)) {
            toast("Photo taken");
        }
    }

    private void toggleRecording() {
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
            context.startService(intent);
            return true;
        } catch (RuntimeException e) {
            toast("The headset's capture service didn't answer");
            return false;
        }
    }

    private void toast(String s) {
        Toast.makeText(context, s, Toast.LENGTH_SHORT).show();
    }

    private Button button(ViewGroup parent, String label) {
        Button b = new Button(context);
        b.setText(label);
        parent.addView(b);
        return b;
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
