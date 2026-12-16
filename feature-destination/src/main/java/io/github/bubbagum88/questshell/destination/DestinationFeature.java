package io.github.bubbagum88.questshell.destination;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.drawable.Drawable;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Root;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Usage;
import io.github.bubbagum88.questshell.core.VrButtons;

import java.util.List;

/** Pause / prelaunch screen for DestinationUiPanelService. */
final public class DestinationFeature implements ShellFeature {
    private static final String TAG = "Betta/Destination";
    private Context context;
    private TextView heading;
    private ImageView icon;
    private Button primary;
    private Button secondary;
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
        icon = root.findViewById(R.id.dest_icon);

        primary = root.findViewById(R.id.dest_primary);
        VrButtons.apply(primary, VrButtons.Style.PRIMARY);
        primary.setOnClickListener(v -> {
            if (prelaunchApp != null) host.sendCommand("systemux resumeDeferredLaunch");
            // v50 VrShell refuses `systemux pauseStateResult` and closes the
            // panel that sent it (spec 46 sec 5.4). Closing this panel hands
            // focus back to the paused app.
            else host.sendCommand("quitAndHide");
        });

        secondary = root.findViewById(R.id.dest_secondary);
        VrButtons.apply(secondary, VrButtons.Style.DANGER);
        secondary.setOnClickListener(v -> {
            if (prelaunchApp != null) host.sendCommand("quitAndHide");
            else quitPausedApp();
        });

        Button sharing = root.findViewById(R.id.dest_sharing);
        VrButtons.apply(sharing, VrButtons.Style.SECONDARY);
        sharing.setOnClickListener(v -> host.open("systemux://sharing"));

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
        prelaunchApp = Uri.parse(route.raw()).getQueryParameter("app");
        refreshLabel();
    }

    @Override public void onShow() { refreshLabel(); }
    @Override public void onAppsChanged(List<AppEntry> apps) {}

    private void refreshLabel() {
        if (heading == null || context == null) return;
        if (prelaunchApp != null && !prelaunchApp.isEmpty()) {
            heading.setText(labelFor(prelaunchApp));
            showIcon(prelaunchApp);
            primary.setText("Open");
            secondary.setText("Cancel");
            VrButtons.apply(secondary, VrButtons.Style.SECONDARY);
            return;
        }
        primary.setText("Resume");
        secondary.setText("Quit");
        VrButtons.apply(secondary, VrButtons.Style.DANGER);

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
        heading.setText(pkg != null ? labelFor(pkg) : "App paused");
        showIcon(pkg);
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

    /** The app's own icon (spec 19: package manager label and icon); hidden when unknown. */
    private void showIcon(String pkg) {
        if (icon == null) return;
        Drawable d = null;
        if (pkg != null) {
            try {
                d = context.getPackageManager().getApplicationIcon(pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        icon.setImageDrawable(d);
        icon.setVisibility(d == null ? View.GONE : View.VISIBLE);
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
