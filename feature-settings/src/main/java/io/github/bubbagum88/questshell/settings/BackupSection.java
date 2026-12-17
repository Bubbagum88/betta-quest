package io.github.bubbagum88.questshell.settings;

import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.bubbagum88.questshell.core.AndroidSettings;
import io.github.bubbagum88.questshell.core.Helper;
import io.github.bubbagum88.questshell.core.SettingsFile;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Export and import of the Android-backed settings as one text file
 * (core's {@link SettingsFile}). The file is {@code betta-settings.txt} in
 * Betta's own external files folder; import accepts only what Settings
 * itself may set.
 */
final class BackupSection implements SettingsSection {
    static final String FILE = "betta-settings.txt";

    @Override public String title() { return "Export and import"; }

    @Override
    public View createView(Context context) {
        LinearLayout box = Ui.column(context);
        File file = file(context);
        box.addView(Ui.text(context, "All settings that Betta sets through Android, in one plain text file:\n"
                + (file == null ? "(no storage folder on this device)" : file.getPath())
                + "\nUSB debugging is never exported or imported."));
        TextView result = Ui.text(context, "");
        Button export = new Button(context);
        Ui.styleButton(export, false);
        export.setText("Export settings");
        export.setAllCaps(false);
        Button imp = new Button(context);
        Ui.styleButton(imp, false);
        imp.setText("Import settings");
        imp.setAllCaps(false);
        export.setOnClickListener(v -> run(context, result, true));
        imp.setOnClickListener(v -> run(context, result, false));
        box.addView(export);
        box.addView(imp);
        box.addView(result);
        return box;
    }

    private static File file(Context context) {
        File dir = context.getExternalFilesDir(null);
        return dir == null ? null : new File(dir, FILE);
    }

    /** One worker thread: the helper start and the file are off the main thread. */
    private static void run(Context context, TextView result, boolean export) {
        Context app = context.getApplicationContext();
        result.setText(export ? "Exporting..." : "Importing...");
        new Thread(() -> {
            String message = export ? doExport(app) : doImport(app);
            result.post(() -> result.setText(message));
        }, "settings-backup").start();
    }

    private static String doExport(Context context) {
        File file = file(context);
        if (file == null) return "No storage folder.";
        List<AndroidSettings.Key> keys = SettingsFile.keys();
        String[] lines = new String[keys.size()];
        for (int i = 0; i < lines.length; i++) lines[i] = AndroidSettings.getCommand(keys.get(i).table, keys.get(i).name);
        String[] answers = Helper.requestAll(context, lines);
        if (answers == null) return "Needs Betta's root helper (LineageOS image).";
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < keys.size(); i++) {
            values.put(keys.get(i).table + "/" + keys.get(i).name, AndroidSettings.parseValue(answers[i]));
        }
        try {
            Files.write(file.toPath(), SettingsFile.write(values).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            return "Couldn't write the file: " + e.getMessage();
        }
        return "Exported to " + file.getPath();
    }

    private static String doImport(Context context) {
        File file = file(context);
        if (file == null || !file.exists()) return "No file to import. Export first, or put "
                + FILE + " in " + (file == null ? "Betta's files folder" : file.getParent());
        String text;
        try {
            text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "Couldn't read the file: " + e.getMessage();
        }
        SettingsFile.Parsed parsed = SettingsFile.parse(text);
        List<String> commands = SettingsFile.putCommands(parsed);
        String[] answers = commands.isEmpty() ? new String[0]
                : Helper.requestAll(context, commands.toArray(new String[0]));
        if (answers == null) return "Needs Betta's root helper (LineageOS image).";
        int failed = 0;
        for (String answer : answers) if (answer == null || !answer.startsWith("ok")) failed++;
        StringBuilder out = new StringBuilder("Applied " + (commands.size() - failed) + " of " + commands.size() + " settings.");
        if (!parsed.rejected.isEmpty()) {
            out.append("\nSkipped ").append(parsed.rejected.size()).append(":");
            for (String line : parsed.rejected) out.append("\n").append(line);
        }
        return out.toString();
    }
}
