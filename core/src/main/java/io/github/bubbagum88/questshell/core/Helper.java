package io.github.bubbagum88.questshell.core;

import android.content.Context;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * Talks to Betta's root helper (xr-home's {@code RootHelper}) for one
 * request. On LineageOS the image's root service starts the helper for
 * Betta only, and runs nothing else, so Settings sends it named commands
 * ("backlight 120", "get fan") instead of shell text. Blocking: call off the
 * main thread. Each call starts a helper, sends one line, reads one answer
 * and closes, so no root process is left running between changes.
 *
 * <p>The answer is "ok ..." or "err ...", or null when the helper couldn't
 * be started or reached.
 */
public final class Helper {
    private static final String HELPER_CLASS = "io.github.bubbagum88.betta.home.RootHelper";

    private Helper() {}

    public static String request(Context context, String line) {
        String[] answers = requestAll(context, line);
        return answers == null ? null : answers[0];
    }

    /**
     * Several requests on one helper start (each start costs a root shell and
     * a few hundred ms). One answer per line, in order; null when the helper
     * couldn't be reached.
     */
    public static String[] requestAll(Context context, String... lines) {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder name = new StringBuilder("betta-set-");
        for (byte x : b) name.append(String.format("%02x", x));
        String cmd = "CLASSPATH=" + context.getApplicationInfo().sourceDir + " app_process /system/bin "
                + HELPER_CLASS + " " + android.os.Process.myUid() + " " + name;
        Process process;
        try {
            process = Runtime.getRuntime().exec(new String[] {"su", "-c", cmd});
        } catch (Exception e) {
            return null;   // no su on this headset
        }
        try {
            long until = SystemClock.uptimeMillis() + 15_000;
            while (SystemClock.uptimeMillis() < until) {
                try (LocalSocket s = new LocalSocket()) {
                    s.connect(new LocalSocketAddress(name.toString(), LocalSocketAddress.Namespace.ABSTRACT));
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    String[] answers = new String[lines.length];
                    for (int i = 0; i < lines.length; i++) {
                        s.getOutputStream().write((lines[i] + "\n").getBytes(StandardCharsets.UTF_8));
                        s.getOutputStream().flush();
                        answers[i] = in.readLine();
                    }
                    return answers;
                } catch (java.io.IOException e) {
                    SystemClock.sleep(200);   // the helper is still starting
                }
            }
            return null;
        } finally {
            process.destroy();
        }
    }
}
