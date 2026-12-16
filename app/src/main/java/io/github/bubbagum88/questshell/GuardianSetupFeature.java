package io.github.bubbagum88.questshell;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.GuardianSetup;
import io.github.bubbagum88.questshell.core.Helper;
import io.github.bubbagum88.questshell.core.Playspace;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.VrButtons;

import java.util.List;
import java.util.function.IntFunction;

/**
 * The play-area setup panel on LineageOS (spec 45; guardian-boundary spec):
 * touch the floor, trace the outline, confirm or redo. The steps live in
 * core's {@link GuardianSetup}; Monado keeps the result ({@link Playspace},
 * docs/PLAYSPACE-LINEAGE.md), sent through Betta's root helper. After each
 * send the panel reads Monado's status back and sends again once if it
 * didn't take (Monado reads its command file, then empties it, so a line
 * can be lost in between).
 *
 * <p>Laid out like the system dialog panel (centred bold title, body text,
 * one row of 40 dp buttons), our own words. Once Monado has the boundary,
 * Home draws it from the status read back here.
 */
final class GuardianSetupFeature implements ShellFeature {
    private static final int LEFT = 0, RIGHT = 1;
    private static final long SAMPLE_MS = 50;

    /** The grip of a hand (0 left, 1 right) in STAGE, or null: HomeRenderer.stageGrip. */
    private final IntFunction<float[]> grip;
    /** Monado's status after a change took: Home draws the boundary from it. */
    private final java.util.function.Consumer<Playspace.Status> applied;
    private final GuardianSetup setup = new GuardianSetup();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Context context;
    private TextView title, body;
    private LinearLayout buttons;
    private boolean busy;

    GuardianSetupFeature(IntFunction<float[]> grip, java.util.function.Consumer<Playspace.Status> applied) {
        this.grip = grip;
        this.applied = applied;
    }

    @Override public String title() { return "Play area"; }
    @Override public boolean fillsSpace() { return false; }
    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        context = parent.getContext();
        float d = context.getResources().getDisplayMetrics().density;
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * d);
        column.setPadding(pad, pad, pad, pad);
        title = new TextView(context);
        title.setTextSize(20);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        column.addView(title);
        body = new TextView(context);
        body.setTextSize(14);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, Math.round(16 * d), 0, Math.round(24 * d));
        column.addView(body);
        buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        column.addView(buttons);
        show();
        return column;
    }

    @Override public void onHide() { main.removeCallbacks(sampler); }

    /** Draws the current step. */
    private void show() {
        buttons.removeAllViews();
        switch (setup.step()) {
            case FLOOR:
                title.setText("Set the floor");
                body.setText("Touch the floor with your right controller, then select Set floor with your left.");
                button("Set floor", this::setFloor);
                break;
            case TRACE:
                title.setText("Draw your play area");
                body.setText("Select Start, then walk the edge of your clear space with your right controller held low."
                        + " Come back to where you began and select Finish.");
                button("Start", () -> { if (setup.startTrace()) { main.post(sampler); show(); } });
                break;
            case TRACING:
                title.setText("Drawing…");
                body.setText(setup.samples() + " points. Select Finish when you are back where you began.");
                button("Finish", () -> {
                    main.removeCallbacks(sampler);
                    if (!setup.finishTrace()) {
                        body.setText("That area is too small or didn't close. Try again: at least 1 m by 1 m.");
                    }
                    show();
                });
                break;
            case CONFIRM:
                title.setText("Use this play area?");
                body.setText(String.format(java.util.Locale.US, "About %.1f m² of clear space.", setup.area().area()));
                button("Redo", () -> { setup.redo(); show(); });
                button("Confirm", this::confirm);
                break;
            case DONE:
                title.setText("Play area set");
                body.setText("Monado keeps it until the headset restarts.");
                break;
        }
    }

    private final Runnable sampler = new Runnable() {
        @Override public void run() {
            float[] g = grip.apply(RIGHT);
            if (g != null && setup.sample(g[0], g[2])) body.setText(setup.samples()
                    + " points. Select Finish when you are back where you began.");
            if (setup.step() == GuardianSetup.Step.TRACING) main.postDelayed(this, SAMPLE_MS);
        }
    };

    private void setFloor() {
        float[] g = grip.apply(RIGHT);
        if (g == null) { body.setText("Your right controller isn't tracked. Bring it into view and try again."); return; }
        String line = setup.touchFloor(g[1]);
        if (line == null) { body.setText("That reading looks wrong. Try again."); return; }
        send(line, true);
    }

    private void confirm() {
        String line = setup.confirm();
        if (line == null) return;
        send(line, false);
    }

    /** Sends one line, checks Monado's status, and sends once more if it didn't take. */
    private void send(String line, boolean floor) {
        if (busy) return;
        busy = true;
        Context app = context.getApplicationContext();
        new Thread(() -> {
            String error = null;
            Playspace.Status took = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                String[] a = Helper.requestAll(app, "playspace " + line);
                if (a == null || a[0] == null) { error = "Couldn't reach Betta's root helper."; break; }
                if (!a[0].startsWith("ok")) { error = a[0].substring(Math.min(4, a[0].length())); break; }
                android.os.SystemClock.sleep(400);   // Monado applies within ~250 ms
                String status = Helper.request(app, "get playspace");
                Playspace.Status st = status != null && status.startsWith("ok ")
                        ? Playspace.parse(status.substring(3).replace('|', '\n')) : null;
                if (setup.applied(st)) {
                    error = null;
                    took = st;
                    break;
                }
                error = "Monado didn't take it.";
            }
            String failed = error;
            Playspace.Status tookStatus = took;
            main.post(() -> {
                if (tookStatus != null) applied.accept(tookStatus);
                busy = false;
                if (failed != null) {
                    // Back a step so the user can retry.
                    if (!floor) setup.redo();
                    body.setText((floor ? "The floor wasn't saved: " : "The play area wasn't saved: ") + failed);
                    if (floor) { buttons.removeAllViews(); button("Retry", this::setFloor); }
                    return;
                }
                show();
            });
        }, "betta-guardian").start();
    }

    private void button(String label, Runnable action) {
        float d = context.getResources().getDisplayMetrics().density;
        Button b = VrButtons.make(context, label, VrButtons.Style.PRIMARY, null);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(40 * d), 1f);
        if (buttons.getChildCount() > 0) lp.leftMargin = Math.round(12 * d);
        buttons.addView(b, lp);
    }
}
