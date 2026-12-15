package io.github.bubbagum88.questshell;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.betta.home.PanelContent;
import io.github.bubbagum88.questshell.core.controllertest.MappingSession;
import io.github.bubbagum88.questshell.core.controllertest.TrackState;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;

/**
 * Controller test: asks for one control at a time, shows the raw bits the
 * pose daemon's shared file reports, records them and saves the result for
 * the PC. Opened by starting Betta Home with the extra "controller_test".
 * Reads /dev/q1track/poses directly (world-readable); polls it on its own
 * thread because the file has no change signal.
 */
final class ControllerTestContent implements PanelContent {
    static final String EXTRA = "controller_test";
    private static final String TAG = "ControllerTest";
    private static final String SHM = "/dev/q1track/poses";
    // Monado's once-a-second frame timing (3 text lines); absent on older builds.
    private static final String FRAMES = "/dev/q1track/frametimes";

    private final Activity activity;
    private final LinearLayout root;
    private final TextView prompt, live, list, perf;
    private final MappingSession session = MappingSession.standard();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private volatile boolean running;
    private final int[] lastBits = new int[2];
    private boolean saved;
    private int shown = -1;

    ControllerTestContent(Context ui, Activity activity) {
        this.activity = activity;
        root = new LinearLayout(ui);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(16, 20, 32));
        root.setPadding(40, 30, 40, 30);
        prompt = text(ui, 40, Color.WHITE);
        live = text(ui, 22, Color.rgb(160, 210, 255));
        list = text(ui, 20, Color.LTGRAY);
        perf = text(ui, 18, Color.rgb(150, 230, 170));
        root.addView(text(ui, 26, Color.rgb(120, 160, 255)));
        ((TextView) root.getChildAt(0)).setText("Controller test");
        root.addView(prompt);
        root.addView(live);
        root.addView(list);
        root.addView(perf);
        render();
    }

    private static TextView text(Context c, int sp, int color) {
        TextView t = new TextView(c);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, 12, 0, 12);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        return t;
    }

    @Override public View view() { return root; }

    @Override public void onShow() {
        if (running) return;
        running = true;
        thread = new HandlerThread("ControllerTest");
        thread.start();
        new Handler(thread.getLooper()).post(this::loop);
    }

    @Override public void onHide() { stop(); }
    @Override public void destroy() { stop(); }

    private void stop() {
        running = false;
        if (thread != null) { thread.quitSafely(); thread = null; }
    }

    private void loop() {
        byte[] a = new byte[TrackState.SIZE], b = new byte[TrackState.SIZE];
        try (RandomAccessFile f = new RandomAccessFile(SHM, "r")) {
            Log.i(TAG, "reading " + SHM + " (" + f.length() + " bytes)");
            long lastUpdate = -1;
            long nextPerf = 0;
            while (running) {
                long now = android.os.SystemClock.elapsedRealtime();
                if (now >= nextPerf) { nextPerf = now + 1000; readFrames(); }
                f.seek(0);
                f.readFully(a);
                f.seek(0);
                f.readFully(b);
                TrackState s = TrackState.parse(a, b);
                if (s != null && s.updateNs != lastUpdate) {
                    lastUpdate = s.updateNs;
                    handle(s);
                } else {
                    Thread.sleep(4);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "cannot read " + SHM + ": " + e);
            final String msg = "Cannot read " + SHM + "\n" + e;
            ui.post(() -> prompt.setText(msg));
        }
    }

    private void readFrames() {
        String text;
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(FRAMES))) {
            StringBuilder b = new StringBuilder();
            for (String line; (line = r.readLine()) != null; ) b.append(line).append('\n');
            text = b.toString().trim();
        } catch (Exception e) {
            text = "frame timing: not available (" + FRAMES + ")";
        }
        final String shown = text;
        ui.post(() -> perf.setText(shown));
    }

    private void handle(TrackState s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            TrackState.Hand h = s.hand[i];
            int changed = h.buttons ^ lastBits[i];
            if (changed != 0) {
                Log.i(TAG, String.format("%s bits 0x%x -> 0x%x (changed 0x%x)", i == 0 ? "left" : "right",
                        lastBits[i], h.buttons, changed));
                lastBits[i] = h.buttons;
            }
            b.append(String.format("%-5s %s bits 0x%04x trig %.2f grip %.2f stick %.2f,%.2f\n",
                    i == 0 ? "LEFT" : "RIGHT", h.connected ? "on " : "OFF", h.buttons, h.trigger, h.grip,
                    h.stickX, h.stickY));
        }
        MappingSession.Step before = session.currentStep();
        boolean finished = session.feed(s);
        if (finished && before != null)
            Log.i(TAG, String.format("step '%s': left 0x%x right 0x%x%s", before.prompt, before.bits[0],
                    before.bits[1], before.skipped ? " (nothing seen)" : ""));
        if (session.done() && !saved) save();
        final String liveText = b.toString();
        ui.post(() -> { live.setText(liveText); if (finished || session.done()) render(); });
    }

    private void save() {
        saved = true;
        String report = session.report();
        for (String line : report.split("\n")) Log.i(TAG, line);
        File dir = activity.getExternalFilesDir(null);
        if (dir == null) { Log.e(TAG, "no external files dir"); return; }
        File out = new File(dir, "controller-test.txt");
        try (FileOutputStream f = new FileOutputStream(out)) {
            f.write(report.getBytes("UTF-8"));
            Log.i(TAG, "saved " + out);
        } catch (Exception e) {
            Log.e(TAG, "cannot save " + out + ": " + e);
        }
    }

    private void render() {
        if (session.done()) {
            prompt.setText("Done. Saved to\nAndroid/data/" + activity.getPackageName() + "/files/controller-test.txt");
        } else {
            prompt.setText("Press: " + session.currentStep().prompt
                    + "\n(let go of everything between steps; 20 s with no input skips it)");
        }
        StringBuilder b = new StringBuilder();
        int i = 0;
        for (MappingSession.Step st : session.steps()) {
            b.append(i < session.index() ? (st.skipped ? "- " : "ok ") : (i == session.index() ? ">> " : "   "))
                    .append(st.prompt);
            if (i < session.index() && !st.skipped)
                b.append(String.format("  L 0x%x R 0x%x", st.bits[0], st.bits[1]));
            b.append('\n');
            i++;
        }
        list.setText(b.toString());
    }
}
