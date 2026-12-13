package io.github.bubbagum88.questshell.destination;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Route;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.Usage;
import io.github.bubbagum88.questshell.core.VrButtons;

import java.util.List;

/** Pause / prelaunch screen for DestinationUiPanelService. */
final public class DestinationFeature implements ShellFeature {
    private Context context;
    private TextView heading;
    private Button primary;
    private Button secondary;
    private String prelaunchApp;
    private ShellHost host;

    @Override public String title() { return ""; }
    @Override public boolean fillsSpace() { return true; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;
        context = parent.getContext();

        View root = LayoutInflater.from(context).inflate(R.layout.destination_view, parent, false);

        heading = root.findViewById(R.id.dest_heading);

        primary = root.findViewById(R.id.dest_primary);
        VrButtons.apply(primary, VrButtons.Style.PRIMARY);
        primary.setOnClickListener(v -> {
            if (prelaunchApp != null) host.sendCommand("systemux resumeDeferredLaunch");
            else host.sendCommand("systemux pauseStateResult resume");
        });

        secondary = root.findViewById(R.id.dest_secondary);
        VrButtons.apply(secondary, VrButtons.Style.DANGER);
        secondary.setOnClickListener(v -> {
            if (prelaunchApp != null) host.sendCommand("quitAndHide");
            else host.sendCommand("systemux pauseStateResult quit", "quitAndHide");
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
        heading.setText(pkg != null ? labelFor(pkg) : "App paused");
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
