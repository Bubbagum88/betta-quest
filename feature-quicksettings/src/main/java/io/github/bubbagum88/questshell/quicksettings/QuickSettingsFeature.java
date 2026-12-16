package io.github.bubbagum88.questshell.quicksettings;

import android.bluetooth.BluetoothAdapter;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import io.github.bubbagum88.questshell.core.AppEntry;
import io.github.bubbagum88.questshell.core.Helper;
import io.github.bubbagum88.questshell.core.MetaPreferences;
import io.github.bubbagum88.questshell.core.Root;
import io.github.bubbagum88.questshell.core.ShellFeature;
import io.github.bubbagum88.questshell.core.ShellHost;
import io.github.bubbagum88.questshell.core.VrButtons;

import java.util.List;
import java.util.Map;

/**
 * Clock, battery, media volume, Wi-Fi and Bluetooth (spec 03, plain-Android
 * parts). Wi-Fi and Bluetooth are status plus a shortcut: an app targeting
 * Android 10 can't switch them itself. Below them, the stock toggles kept in
 * Meta's settings store (spec 14): mic off, do not disturb, hand tracking,
 * read and set as root; greyed with the reason when root or the tool is
 * missing (spec 14, our changes).
 */
public final class QuickSettingsFeature implements ShellFeature {
    private Context context;
    private ShellHost host;
    private AudioManager audio;
    private TextView battery, wifi, bluetooth;
    private SeekBar volume;
    private boolean userDragging;
    private boolean listening;
    private LinearLayout toggles;
    /** Wi-Fi, Bluetooth and wireless debugging, through the root helper (Lineage). */
    private LinearLayout radios;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) showBattery(intent);
            else showRadios();
        }
    };

    /** Volume keys write the new level to Settings.System; follow it there. */
    private final ContentObserver volumeObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            showVolume();
        }
    };

    @Override public io.github.bubbagum88.questshell.core.Slot slot() { return io.github.bubbagum88.questshell.core.Slot.QUICK_SETTINGS; }
    @Override public String title() { return "Quick settings"; }

    @Override public boolean fillsSpace() { return false; }

    @Override
    public View createView(ShellHost host, ViewGroup parent) {
        this.host = host;

        context = parent.getContext();
        audio = context.getSystemService(AudioManager.class);
        float density = context.getResources().getDisplayMetrics().density;
        int gap = Math.round(16 * density);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextClock clock = new TextClock(context);
        clock.setFormat12Hour("h:mm a");
        clock.setFormat24Hour("HH:mm");
        style(clock);
        row.addView(clock);

        battery = label(row, gap);

        // Betta's own settings: reachable from here, never only from the bar's dev tab.
        Button betta = new Button(context);
        betta.setText("Settings");
        betta.setAllCaps(false);
        betta.setOnClickListener(v -> { if (host != null) host.open("systemux://settings"); });
        row.addView(betta);

        TextView volumeLabel = label(row, gap);
        volumeLabel.setText("Volume");
        volume = new SeekBar(context);
        volume.setMax(100);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                        StatusText.volumeIndex(progress, max), 0);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { userDragging = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) { userDragging = false; showVolume(); }
        });
        row.addView(volume, new LinearLayout.LayoutParams(Math.round(200 * density),
                ViewGroup.LayoutParams.WRAP_CONTENT));

        wifi = label(row, gap);
        row.addView(shortcut("Wi-Fi settings", Settings.ACTION_WIFI_SETTINGS));
        bluetooth = label(row, gap);
        row.addView(shortcut("Bluetooth settings", Settings.ACTION_BLUETOOTH_SETTINGS));
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.addView(row);
        toggles = new LinearLayout(context);
        toggles.setOrientation(LinearLayout.HORIZONTAL);
        toggles.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(scroll);
        column.addView(toggles);
        radios = new LinearLayout(context);
        radios.setOrientation(LinearLayout.HORIZONTAL);
        radios.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView radioScroll = new HorizontalScrollView(context);
        radioScroll.addView(radios);
        column.addView(radioScroll);
        return column;
    }

    /** Reads Meta's toggles as root, off the main thread, then draws them. */
    private void readToggles() {
        if (toggles == null) return;
        new Thread(() -> {
            String problem = null;
            Map<String, String> values = null;
            if (!Root.available()) {
                problem = "Mic, do not disturb and hand tracking need root.";
            } else if (!Root.hasTool(MetaPreferences.TOOL)) {
                problem = "This firmware has no " + MetaPreferences.TOOL + ".";
            } else {
                Root.Result result = Root.run(MetaToggles.readCommand(), 15);
                if (result.ok()) values = MetaPreferences.parse(result.output);
                else problem = "Couldn't read Meta's toggles (exit " + result.code + ").";
            }
            String shownProblem = problem;
            Map<String, String> shown = values;
            main.post(() -> drawToggles(shown, shownProblem));
        }, "quicksettings-meta").start();
    }

    private void drawToggles(Map<String, String> values, String problem) {
        toggles.removeAllViews();
        float density = context.getResources().getDisplayMetrics().density;
        for (MetaToggles.Toggle t : MetaToggles.ALL) {
            Switch view = new Switch(context);
            view.setText(t.label);
            style(view);
            Boolean on = values == null ? null : t.isOn(values);
            view.setChecked(on != null && on);
            view.setEnabled(problem == null && on != null);
            view.setOnCheckedChangeListener((b, checked) -> setToggle(t, checked));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(16 * density);
            toggles.addView(view, lp);
        }

        Button resetBtn = VrButtons.make(context, "Reset view", VrButtons.Style.PILL, v -> {
            if (host != null) host.resetView();
        });
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.rightMargin = Math.round(16 * density);
        toggles.addView(resetBtn, btnLp);

        if (problem != null) {
            TextView why = new TextView(context);
            why.setText(problem);
            style(why);
            toggles.addView(why);
        }
    }

    /** Reads the radios in one helper start, off the main thread, then draws them. */
    private void readRadios() {
        if (radios == null) return;
        new Thread(() -> {
            String[] answers = Helper.requestAll(context, Radios.readCommands());
            main.post(() -> drawRadios(answers));
        }, "quicksettings-radios").start();
    }

    private void drawRadios(String[] answers) {
        radios.removeAllViews();
        float density = context.getResources().getDisplayMetrics().density;
        if (answers == null) {
            TextView why = new TextView(context);
            why.setText("Wi-Fi, Bluetooth and wireless debugging switches need Betta's root helper (LineageOS image).");
            style(why);
            radios.addView(why);
            addMicSwitch(density);
            return;
        }
        for (int i = 0; i < Radios.ALL.length; i++) {
            Radios.Radio radio = Radios.ALL[i];
            Switch view = new Switch(context);
            view.setText(radio.label);
            style(view);
            view.setChecked(radio.isOn(answers[i]));
            view.setEnabled(radio.known(answers[i]));
            view.setOnCheckedChangeListener((b, checked) -> setRadio(radio, checked));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(16 * density);
            radios.addView(view, lp);
        }
        addMicSwitch(density);
    }

    /** Microphone mute through Android's AudioManager (normal permission, no root needed). */
    private void addMicSwitch(float density) {
        android.media.AudioManager audio =
                (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return;
        Switch view = new Switch(context);
        view.setText("Mute microphone");
        style(view);
        view.setChecked(audio.isMicrophoneMute());
        view.setOnCheckedChangeListener((b, checked) -> {
            try {
                audio.setMicrophoneMute(checked);
            } catch (SecurityException e) {
                b.setChecked(audio.isMicrophoneMute());
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(16 * density);
        radios.addView(view, lp);
    }

    private void setRadio(Radios.Radio radio, boolean on) {
        new Thread(() -> {
            Helper.request(context, radio.setCommand(on));
            readRadios();
        }, "quicksettings-radios").start();
    }

    private void setToggle(MetaToggles.Toggle toggle, boolean on) {
        new Thread(() -> {
            for (String command : toggle.setCommands(on)) Root.run(command, 15);
            readToggles();
        }, "quicksettings-meta").start();
    }

    @Override public void onAppsChanged(List<AppEntry> apps) {}

    @Override
    public void onShow() {
        if (listening || context == null) return;
        listening = true;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        // Battery is a sticky broadcast: registering returns the current state.
        Intent sticky = context.registerReceiver(changes, filter);
        if (sticky != null && Intent.ACTION_BATTERY_CHANGED.equals(sticky.getAction())) showBattery(sticky);
        context.getContentResolver().registerContentObserver(
                Settings.System.CONTENT_URI, true, volumeObserver);
        showVolume();
        showRadios();
        readToggles();
        readRadios();
    }

    @Override
    public void onHide() {
        if (!listening) return;
        listening = false;
        context.unregisterReceiver(changes);
        context.getContentResolver().unregisterContentObserver(volumeObserver);
    }

    private void showVolume() {
        if (userDragging) return;
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        volume.setProgress(StatusText.volumePercent(audio.getStreamVolume(AudioManager.STREAM_MUSIC), max));
    }

    private void showBattery(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        boolean plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        battery.setText(StatusText.battery(level, scale, plugged));
    }

    private void showRadios() {
        WifiManager wifiManager = context.getSystemService(WifiManager.class);
        boolean wifiOn = wifiManager != null && wifiManager.isWifiEnabled();
        wifi.setText(StatusText.wifi(wifiOn, wifiConnected()));
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        bluetooth.setText(StatusText.bluetooth(adapter == null ? null : adapter.isEnabled()));
    }

    private boolean wifiConnected() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        for (Network network : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
        }
        return false;
    }

    private TextView label(LinearLayout row, int gapBefore) {
        TextView view = new TextView(context);
        style(view);
        view.setPadding(gapBefore, 0, gapBefore / 2, 0);
        row.addView(view);
        return view;
    }

    private void style(TextView view) {
        view.setTextColor(context.getColor(io.github.bubbagum88.questshell.core.R.color.vr_text_primary));
        view.setTextSize(15);
    }

    /** On stock Quest firmware VrShell opens Meta's own page for these (not yet tried). */
    private Button shortcut(String text, String action) {
        Button button = new Button(context);
        button.setText(text);
        button.setAllCaps(false);
        // Through the host, so Home opens the page in a window inside Home
        // instead of leaving it for Android's flat screen.
        button.setOnClickListener(v -> host.startSystemActivity(new Intent(action)));
        return button;
    }
}
