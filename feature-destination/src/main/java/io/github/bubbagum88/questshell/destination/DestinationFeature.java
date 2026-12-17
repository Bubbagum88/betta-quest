package io.github.bubbagum88.questshell.destination;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Root;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Usage;

import java.util.List;

/** Pause / prelaunch screen for DestinationUiPanelService. */
final public class DestinationFeature implements ShellFeature {
    private static final String TAG = "Betta/Destination";
    private Context context;
    private TextView heading;
    private Button primary;
    private Button secondary;
    private View back, contextual;
    private String prelaunchApp;
    /** The app the pause view is about (null when unknown). */
    private String pausedApp;
    private View root;
    private ShellHost host;

    @Override public String title() { return ""; }
    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        context = parent.getContext();

        root = LayoutInflater.from(context).inflate(R.layout.destination_view, parent, false);

        heading = root.findViewById(R.id.dest_heading);

        primary = root.findViewById(R.id.dest_primary);
        PauseButtons.pill(primary, true);
        // Pause only (prelaunch hides it). v50 VrShell refuses `systemux
        // pauseStateResult` and closes the panel that sent it (spec 46 sec
        // 5.4). Closing this panel hands focus back to the paused app.
        primary.setOnClickListener(v -> host.sendCommand("quitAndHide"));

        secondary = root.findViewById(R.id.dest_secondary);
        PauseButtons.pill(secondary, false);
        secondary.setOnClickListener(v -> {
            if (prelaunchApp != null) {
                // Stock prelaunch "Open": let the deferred launch go, then close.
                host.sendCommand("systemux resumeDeferredLaunch");
                host.sendCommand("quitAndHide");
            } else {
                quitPausedApp();
            }
        });

        // Stock prelaunch back button: to the Library.
        back = root.findViewById(R.id.dest_back);
        back.setBackground(PauseButtons.roundButton(context));
        back.setOnClickListener(v -> host.open("systemux://library"));

        // Stock's pause row has screenshot, record and cast buttons (plus
        // Meta's report and invite). Betta's captures live in its sharing
        // panel, so the row holds stock's rectangular Sharing button that
        // opens it.
        ViewGroup row = root.findViewById(R.id.dest_contextual);
        contextual = row;
        row.addView(PauseButtons.rectangle(context, "Sharing", v -> host.open("systemux://sharing")));

        refreshLabel();
        return root;
    }

    @Override
    public void onLink(Route route) {
        if (route == null || route.raw().isEmpty()) {
            prelaunchApp = null;
            refreshLabel();
            return;
        }
        String app = Uri.parse(route.raw()).getQueryParameter("app");
        prelaunchApp = app == null || app.isEmpty() ? null : app;
        refreshLabel();
    }

    @Override public void onShow() { refreshLabel(); }
    @Override public void onAppsChanged(List<AppEntry> apps) {}

    private void refreshLabel() {
        if (heading == null || context == null) return;
        boolean prelaunch = prelaunchApp != null;
        back.setVisibility(prelaunch ? View.VISIBLE : View.GONE);
        contextual.setVisibility(prelaunch ? View.GONE : View.VISIBLE);
        primary.setVisibility(prelaunch ? View.GONE : View.VISIBLE);
        if (prelaunch) {
            // Stock prelaunch for an app that is ready: only "Open", in the
            // secondary slot (install, purchase and join states are store/account).
            heading.setText(labelFor(prelaunchApp));
            secondary.setText("Open");
            return;
        }
        // Stock: Resume is the primary (accent) button, Quit the secondary one.
        primary.setText("Resume");
        secondary.setText("Quit");

        String pkg = null;
        List<String> recent = Usage.foregroundSince(context, System.currentTimeMillis() - 3600_000L);
        String self = context.getPackageName();
        for (int i = recent.size() - 1; i >= 0; i--) {
            String p = recent.get(i);
            if (!p.equals(self) && !"com.oculus.vrshell".equals(p) && !"com.oculus.shellenv".equals(p)) {
                pkg = p;
                break;
            }
        }
        pausedApp = pkg;
        heading.setText(pkg != null ? labelFor(pkg) : "Unknown app");
    }

    /**
     * v50 VrShell has no panel word that quits an immersive app
     * (`systemux pauseStateResult` is refused, spec 46 sec 5.4), so stop the
     * app as root, then close this panel. Without root or a known app, only
     * the panel closes.
     */
    private void quitPausedApp() {
        String pkg = pausedApp;
        if (pkg == null || !pkg.matches("[A-Za-z0-9_.]+")) {
            Log.w(TAG, "quit: no paused app known, closing the panel only");
            host.sendCommand("quitAndHide");
            return;
        }
        View view = root;
        new Thread(() -> {
            Root.Result result = Root.run("am force-stop " + pkg, 15);
            Log.i(TAG, "quit " + pkg + ": code " + result.code
                    + (result.output.isEmpty() ? "" : ", " + result.output));
            view.post(() -> host.sendCommand("quitAndHide"));
        }, "destination-quit").start();
    }

    private String labelFor(String pkg) {
        PackageManager pm = context.getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
