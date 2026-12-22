package io.github.bubbagum88.betta.home;

import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

/**
 * Betta Home's root helper (VrShell rewrite plan, step 3). Not part of the
 * app's process: Betta starts it with
 * {@code su -c "CLASSPATH=<Betta's APK> app_process /system/bin <this class> <uid> <name>"}.
 * Launching another app onto Home's own display needs INTERNAL_SYSTEM_WINDOW
 * and pointing into it needs INJECT_EVENTS, both signature-only (AOSP 10).
 *
 * <p>Safety: it listens on one abstract socket with a random name, serves
 * one connection, refuses any peer whose uid isn't Betta's, takes only the
 * four commands below, and exits when that connection closes or none comes
 * within 30 s. It writes no files of its own, so uninstalling Betta leaves
 * nothing; the one exception is "capture", which saves the photos and videos
 * the user asked for under /sdcard/Oculus, like any camera app.
 *
 * <pre>
 * launch DISPLAY COMPONENT              am start --display DISPLAY -n COMPONENT
 * intent DISPLAY HEX                    a whole Intent (a marshalled Parcel, hex), started on DISPLAY
 * touch DISPLAY ACTION X Y DOWNTIME     one MotionEvent on DISPLAY
 * scroll DISPLAY X Y V                  one mouse-wheel scroll of V lines (positive: up) at X, Y on DISPLAY
 * key DISPLAY KEYCODE                   key down + up on DISPLAY
 * text DISPLAY HEX                      UTF-8 text (hex-encoded), typed as key events
 * get fan                               fan state, as the kernel prints it ("RPM: N")
 * get backlight                         display backlight, "N MAX"
 * backlight N                           display backlight, 1 to the panel's maximum
 * get led                               status LED, "R G B"
 * led R G B                             status LED, each 0 to 255 (0 0 0 = off)
 * rootaccess on|off                     adb-shell root, the flag the image's root service reads
 * get rootaccess                        "on" or "off"
 * pair left|right                       Meta's pairing_ctl, 30 s window (15 s was too short on the headset)
 * setting get TABLE KEY                 an Android setting, only the keys in core's AndroidSettings
 * setting put TABLE KEY VALUE           the same, value checked against that key's pattern
 * wifi on|off, bluetooth on|off         svc wifi / svc bluetooth enable|disable
 * theme day|night|auto                  cmd uimode night no|yes|auto
 * adbwifi on|off                      adb over Wi-Fi: persist.adb.tcp.port and service.adb.tcp.port 5555 or empty, then restart adbd
 * get adbwifi                           "on|off IP PORT" (IP is - when there is no Wi-Fi address)
 * app stop|clear|uninstall PKG          force stop, clear data, uninstall; never a system or Betta package (core's AppCommands)
 * storage trim                        free every app's cache (pm trim-caches)
 * perm grant|revoke PKG PERMISSION      a runtime permission from AppCommands' list
 * timezone ID                          the time zone, an id from core's TimeZones list (cmd alarm set-timezone)
 * get timezone                          the saved zone id (persist.sys.timezone), or "-"
 * locale TAG                           the system language, a tag from core's Locales list
 * get locale                            the saved language tag (persist.sys.locale), or "-"
 * prop NAME                            a read-only property from core's SystemProps list
 * get mac                             the Wi-Fi hardware address (wlan0), or "-"
 * get wifi|bluetooth|theme              "on" or "off"; the theme as "day", "night" or "auto"
 * capture photo                         screencap into core's ScreenGrab photo path, media-scanned; "ok PATH"
 * capture video start                   screenrecord into ScreenGrab's video path, detached; "ok PATH"
 * capture video stop                    SIGINT to screenrecord, wait for the file, media-scan it; "ok PATH"
 * get capture                           "on" while a screenrecord runs, else "off"
 * playspace LINE                        one floor/boundary command for Monado (core's Playspace checks it)
 * get playspace                         Monado's playspace status file, lines joined with "|"
 * </pre>
 * The last two serve Betta's Settings on LineageOS. They take no free text:
 * each argument is checked against a fixed list before anything runs.
 */
public final class RootHelper {
    private RootHelper() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) { System.err.println("usage: RootHelper UID NAME"); System.exit(2); }
        int allowedUid = Integer.parseInt(args[0]);
        if (Looper.myLooper() == null) Looper.prepare();
        LocalServerSocket server = new LocalServerSocket(args[1]);
        Thread watchdog = new Thread(() -> { SystemClock.sleep(30_000); System.exit(3); });
        watchdog.setDaemon(true);
        watchdog.start();
        LocalSocket client = server.accept();
        server.close();   // one client only
        if (client.getPeerCredentials().getUid() != allowedUid) {
            System.err.println("refused uid " + client.getPeerCredentials().getUid());
            System.exit(4);
        }
        Injector injector = new Injector();
        BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
        OutputStream out = client.getOutputStream();
        String line;
        // The watchdog only guards the wait for a client; from here, EOF ends us.
        while ((line = in.readLine()) != null) {
            String answer;
            try {
                answer = handle(line.trim().split(" "), injector);
            } catch (Exception e) {
                answer = "err " + e;
            }
            out.write((answer.replace('\n', ' ') + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        System.exit(0);
    }

    private static String handle(String[] a, Injector injector) throws Exception {
        switch (a[0]) {
            case "launch": {
                int display = Integer.parseInt(a[1]);
                String component = a[2];
                if (!component.matches("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+")) return "err bad component";
                Process p = new ProcessBuilder("am", "start", "--display", String.valueOf(display),
                        "-n", component, "-f", "0x10000000").redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8);
                int code = p.waitFor();
                return (code == 0 && !text.contains("Error") ? "ok " : "err ") + text.trim();
            }
            case "intent": {
                // The whole intent (action, data, type, extras, flags), so a share, an uninstall
                // or an open-file lands in a window too, not only a launcher start.
                int display = Integer.parseInt(a[1]);
                String hex = a.length > 2 ? a[2] : "";
                if (hex.isEmpty() || hex.length() % 2 != 0 || !hex.matches("[0-9a-f]*")) return "err bad intent";
                byte[] bytes = new byte[hex.length() / 2];
                for (int i = 0; i < bytes.length; i++)
                    bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
                android.os.Parcel parcel = android.os.Parcel.obtain();
                android.content.Intent intent;
                try {
                    parcel.unmarshall(bytes, 0, bytes.length);
                    parcel.setDataPosition(0);
                    intent = android.content.Intent.CREATOR.createFromParcel(parcel);
                } finally {
                    parcel.recycle();
                }
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                return starter().start(intent, display);
            }
            case "touch": {
                int display = Integer.parseInt(a[1]);
                int action = Integer.parseInt(a[2]);
                float x = Float.parseFloat(a[3]), y = Float.parseFloat(a[4]);
                long downTime = Long.parseLong(a[5]);
                MotionEvent ev = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
                ev.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                boolean ok = injector.inject(ev, display);
                ev.recycle();
                return ok ? "ok" : "err inject";
            }
            case "scroll": {
                int display = Integer.parseInt(a[1]);
                float x = Float.parseFloat(a[2]), y = Float.parseFloat(a[3]), v = Float.parseFloat(a[4]);
                MotionEvent.PointerProperties props = new MotionEvent.PointerProperties();
                props.id = 0;
                props.toolType = MotionEvent.TOOL_TYPE_MOUSE;
                MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
                coords.x = x;
                coords.y = y;
                coords.setAxisValue(MotionEvent.AXIS_VSCROLL, v);
                long now = SystemClock.uptimeMillis();
                MotionEvent ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1,
                        new MotionEvent.PointerProperties[] {props}, new MotionEvent.PointerCoords[] {coords},
                        0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0);
                boolean ok = injector.inject(ev, display);
                ev.recycle();
                return ok ? "ok" : "err inject";
            }
            case "key": {
                int display = Integer.parseInt(a[1]);
                int code = Integer.parseInt(a[2]);
                long now = SystemClock.uptimeMillis();
                boolean ok = true;
                for (int action : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                    KeyEvent ev = new KeyEvent(now, now, action, code, 0, 0,
                            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD);
                    ok &= injector.inject(ev, display);
                }
                return ok ? "ok" : "err inject";
            }
            case "text": {
                // Hex so spaces and any character survive the line protocol.
                int display = Integer.parseInt(a[1]);
                String hex = a.length > 2 ? a[2] : "";
                if (hex.length() % 2 != 0 || !hex.matches("[0-9a-f]*")) return "err bad text";
                byte[] bytes = new byte[hex.length() / 2];
                for (int i = 0; i < bytes.length; i++)
                    bytes[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
                char[] chars = new String(bytes, StandardCharsets.UTF_8).toCharArray();
                KeyEvent[] events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(chars);
                if (events == null) return "err no keys for that text";
                boolean ok = true;
                for (KeyEvent ev : events) ok &= injector.inject(KeyEvent.changeTimeRepeat(ev, SystemClock.uptimeMillis(), 0), display);
                return ok ? "ok" : "err inject";
            }
            case "backlight": {
                if (a.length != 2 || !a[1].matches("[0-9]{1,3}")) return "err bad backlight";
                int max = Integer.parseInt(readFile(BACKLIGHT + "/max_brightness"));
                int v = Integer.parseInt(a[1]);
                if (v < 1 || v > max) return "err backlight out of range 1.." + max;   // 0 would black the display
                writeFile(BACKLIGHT + "/brightness", String.valueOf(v));
                return "ok";
            }
            case "rootaccess": {
                if (a.length != 2 || !(a[1].equals("on") || a[1].equals("off"))) return "err bad rootaccess";
                writeFile(ROOT_ACCESS, a[1].equals("on") ? "1" : "0");
                return "ok";
            }
            case "led": {
                if (a.length != 4) return "err bad led";
                String[] names = {"red", "green", "blue"};
                int[] v = new int[3];
                for (int i = 0; i < 3; i++) {
                    if (!a[i + 1].matches("[0-9]{1,3}") || (v[i] = Integer.parseInt(a[i + 1])) > 255)
                        return "err led values are 0..255";
                }
                for (int i = 0; i < 3; i++) writeFile("/sys/class/leds/" + names[i] + "/brightness", String.valueOf(v[i]));
                return "ok";
            }
            case "get": {
                if (a.length == 2 && a[1].equals("playspace")) {
                    java.io.File f = new java.io.File(io.github.bubbagum88.questshell.core.Playspace.STATUS_FILE);
                    if (!f.canRead()) return "err no playspace (Monado not running?)";
                    return "ok " + readFile(f.getPath()).replace("\n", "|");
                }
                if (a.length == 2 && a[1].equals("capture"))
                    return "ok " + (screenrecordRunning() ? "on" : "off");
                if (a.length == 2 && a[1].equals("backlight"))
                    return "ok " + readFile(BACKLIGHT + "/brightness") + " " + readFile(BACKLIGHT + "/max_brightness");
                if (a.length == 2 && a[1].equals("rootaccess")) {
                    java.io.File f = new java.io.File(ROOT_ACCESS);
                    return "ok " + (f.exists() && readFile(ROOT_ACCESS).equals("1") ? "on" : "off");
                }
                if (a.length == 2 && a[1].equals("led"))
                    return "ok " + readFile("/sys/class/leds/red/brightness") + " "
                            + readFile("/sys/class/leds/green/brightness") + " "
                            + readFile("/sys/class/leds/blue/brightness");
                if (a.length == 2 && (a[1].equals("wifi") || a[1].equals("bluetooth"))) {
                    // Android keeps 0 for off; Wi-Fi's 2 and 3 are "turning on" and "enabled".
                    Process p = new ProcessBuilder("settings", "get", "global", a[1].equals("wifi") ? "wifi_on" : "bluetooth_on")
                            .redirectErrorStream(true).start();
                    String v = new String(readAll(p), StandardCharsets.UTF_8).trim();
                    return p.waitFor() != 0 ? "err " + v : "ok " + (v.isEmpty() || v.equals("0") || v.equals("null") ? "off" : "on");
                }
                if (a.length == 2 && a[1].equals("adbwifi")) {
                    Process p = new ProcessBuilder("getprop", "persist.adb.tcp.port").redirectErrorStream(true).start();
                    String port = new String(readAll(p), StandardCharsets.UTF_8).trim();
                    String ip = "-";
                    java.net.NetworkInterface wlan = java.net.NetworkInterface.getByName("wlan0");
                    if (wlan != null) {
                        for (java.net.InetAddress addr : java.util.Collections.list(wlan.getInetAddresses())) {
                            if (addr instanceof java.net.Inet4Address) { ip = addr.getHostAddress(); break; }
                        }
                    }
                    boolean on = port.matches("[0-9]+") && !port.equals("0");
                    return "ok " + (on ? "on" : "off") + " " + ip + " " + (on ? port : "-");
                }
                if (a.length == 2 && a[1].equals("mac")) {
                    java.io.File f = new java.io.File("/sys/class/net/wlan0/address");
                    String mac = f.canRead() ? readFile(f.getPath()) : "";
                    return "ok " + (mac.matches("([0-9a-f]{2}:){5}[0-9a-f]{2}") ? mac : "-");
                }
                if (a.length == 2 && a[1].equals("timezone")) {
                    Process p = new ProcessBuilder("getprop", "persist.sys.timezone").redirectErrorStream(true).start();
                    String id = io.github.bubbagum88.questshell.core.TimeZones.normalise(
                            new String(readAll(p), StandardCharsets.UTF_8));
                    return "ok " + (id == null ? "-" : id);
                }
                if (a.length == 2 && a[1].equals("locale")) {
                    Process p = new ProcessBuilder("getprop", "persist.sys.locale").redirectErrorStream(true).start();
                    String tag = io.github.bubbagum88.questshell.core.Locales.normalise(
                            new String(readAll(p), StandardCharsets.UTF_8));
                    return "ok " + (tag == null ? "-" : tag);
                }
                if (a.length == 2 && a[1].equals("theme")) {
                    Process p = new ProcessBuilder("cmd", "uimode", "night").redirectErrorStream(true).start();
                    String v = new String(readAll(p), StandardCharsets.UTF_8).trim().toLowerCase();
                    if (p.waitFor() != 0) return "err " + v;
                    return "ok " + (v.endsWith("yes") ? "night" : v.endsWith("auto") ? "auto" : "day");
                }
                if (a.length != 2 || !a[1].equals("fan")) return "err bad get";
                // The hwmon number varies from boot to boot, so look it up.
                java.io.File[] dirs = new java.io.File("/sys/devices/oculus,fan/hwmon").listFiles();
                if (dirs == null) return "err no fan";
                for (java.io.File d : dirs) {
                    java.io.File pwm = new java.io.File(d, "pwm1");
                    if (d.getName().startsWith("hwmon") && pwm.canRead())
                        return "ok " + new String(java.nio.file.Files.readAllBytes(pwm.toPath()),
                                StandardCharsets.UTF_8).trim();
                }
                return "err no fan";
            }
            case "pair": {
                if (a.length != 2 || !(a[1].equals("left") || a[1].equals("right"))) return "err bad pair";
                Process p = new ProcessBuilder("pairing_ctl", "start", a[1].equals("left") ? "-l" : "-r",
                        "0", "-t", "30").redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8);
                return (p.waitFor() == 0 ? "ok " : "err ") + text.trim();
            }
            case "setting": {
                if (a.length < 4 || !(a[1].equals("get") || a[1].equals("put"))) return "err bad setting";
                boolean put = a[1].equals("put");
                if (put != (a.length == 5)) return "err bad setting";
                String why = io.github.bubbagum88.questshell.core.AndroidSettings
                        .check(a[2], a[3], put ? a[4] : null);
                if (why != null) return "err " + why;
                Process p = (put ? new ProcessBuilder("settings", "put", a[2], a[3], a[4])
                        : new ProcessBuilder("settings", "get", a[2], a[3])).redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 ? "ok " : "err ") + text;
            }
            case "wifi":
            case "bluetooth": {
                if (a.length != 2 || !(a[1].equals("on") || a[1].equals("off"))) return "err bad " + a[0];
                Process p = new ProcessBuilder("svc", a[0], a[1].equals("on") ? "enable" : "disable")
                        .redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 ? "ok " : "err ") + text;
            }
            case "adbwifi": {
                if (a.length != 2 || !(a[1].equals("on") || a[1].equals("off"))) return "err bad adbwifi";
                String port = a[1].equals("on") ? "5555" : "";
                // persist. survives a reboot; service. is what adbd reads now.
                for (String key : new String[] {"persist.adb.tcp.port", "service.adb.tcp.port"}) {
                    Process p = new ProcessBuilder("setprop", key, port).redirectErrorStream(true).start();
                    String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                    if (p.waitFor() != 0) return "err " + text;
                }
                // Restarting adbd drops a USB adb session for a few seconds.
                Process p = new ProcessBuilder("setprop", "ctl.restart", "adbd").redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 ? "ok " : "err ") + text;
            }
            case "app": {
                if (a.length != 3 || !(a[1].equals("stop") || a[1].equals("clear") || a[1].equals("uninstall"))) return "err bad app";
                String why = io.github.bubbagum88.questshell.core.AppCommands.check(a[2]);
                if (why != null) return "err " + a[2] + ": " + why;
                ProcessBuilder pb = a[1].equals("stop") ? new ProcessBuilder("am", "force-stop", a[2])
                        : a[1].equals("clear") ? new ProcessBuilder("pm", "clear", a[2])
                        : new ProcessBuilder("pm", "uninstall", a[2]);
                Process p = pb.redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                boolean failed = p.waitFor() != 0 || text.contains("Failure") || text.contains("Exception");
                return (failed ? "err " : "ok ") + text;
            }
            case "storage": {
                // Fixed command: ask the package manager to free cache space. No free text.
                if (a.length != 2 || !a[1].equals("trim")) return "err bad storage";
                Process p = new ProcessBuilder("pm", "trim-caches", "9000000000000").redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 && !text.contains("Exception") ? "ok " : "err ") + text;
            }
            case "perm": {
                if (a.length != 4 || !(a[1].equals("grant") || a[1].equals("revoke"))) return "err bad perm";
                String why = io.github.bubbagum88.questshell.core.AppCommands.check(a[2]);
                if (why != null) return "err " + a[2] + ": " + why;
                if (!io.github.bubbagum88.questshell.core.AppCommands.permissionAllowed(a[3])) return "err permission not allowed";
                Process p = new ProcessBuilder("pm", a[1], a[2], a[3]).redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 && !text.contains("Exception") ? "ok " : "err ") + text;
            }
            case "timezone": {
                if (a.length != 2 || !io.github.bubbagum88.questshell.core.TimeZones.allowed(a[1])) return "err bad timezone";
                Process p = new ProcessBuilder("cmd", "alarm", "set-timezone", a[1]).redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 && !text.toLowerCase().contains("error") ? "ok " : "err ") + text;
            }
            case "locale": {
                if (a.length != 2 || !io.github.bubbagum88.questshell.core.Locales.allowed(a[1])) return "err bad locale";
                setLocale(a[1]);
                return "ok";
            }
            case "prop": {
                if (a.length != 2 || !io.github.bubbagum88.questshell.core.SystemProps.allowed(a[1])) return "err bad prop";
                Process p = new ProcessBuilder("getprop", a[1]).redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 ? "ok " : "err ") + (text.isEmpty() ? "-" : text);
            }
            case "theme": {
                if (a.length != 2) return "err bad theme";
                String mode = a[1].equals("day") ? "no" : a[1].equals("night") ? "yes" : a[1].equals("auto") ? "auto" : null;
                if (mode == null) return "err bad theme";
                Process p = new ProcessBuilder("cmd", "uimode", "night", mode).redirectErrorStream(true).start();
                String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                return (p.waitFor() == 0 ? "ok " : "err ") + text;
            }
            case "playspace": {
                // Floor and boundary for Monado on Lineage. The line is rebuilt
                // from the arguments and must be one core's Playspace makes.
                String line = String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length));
                if (!io.github.bubbagum88.questshell.core.Playspace.valid(line)) return "err bad playspace";
                java.io.File f = new java.io.File(io.github.bubbagum88.questshell.core.Playspace.COMMAND_FILE);
                if (!f.exists()) return "err no playspace (Monado not running?)";
                // Append: Monado empties the file once it has applied what is there.
                java.nio.file.Files.write(f.toPath(), (line + "\n").getBytes(StandardCharsets.UTF_8),
                        java.nio.file.StandardOpenOption.APPEND);
                return "ok";
            }
            case "capture": {
                // Lineage has no Horizon media service, so the Sharing panel's
                // Photo and Video tiles land here. Paths come only from core's
                // ScreenGrab, never from the socket. What this captures is the
                // display as scanned out: both eyes side by side, lens-warped.
                java.util.Calendar now = java.util.Calendar.getInstance();
                if (a.length == 2 && a[1].equals("photo")) {
                    String path = io.github.bubbagum88.questshell.core.ScreenGrab.photoPath(now);
                    new java.io.File(path).getParentFile().mkdirs();
                    Process p = new ProcessBuilder("screencap", "-p", path).redirectErrorStream(true).start();
                    String text = new String(readAll(p), StandardCharsets.UTF_8).trim();
                    if (p.waitFor() != 0 || !new java.io.File(path).isFile()) return "err " + text;
                    mediaScan(path);
                    return "ok " + path;
                }
                if (a.length == 3 && a[1].equals("video") && a[2].equals("start")) {
                    if (screenrecordRunning()) return "err already recording";
                    String path = io.github.bubbagum88.questshell.core.ScreenGrab.videoPath(now);
                    new java.io.File(path).getParentFile().mkdirs();
                    // setsid: its own session, so it outlives this helper (which
                    // exits as soon as the panel's request closes). Output to
                    // /dev/null, not a pipe to a process that is about to go.
                    java.io.File devNull = new java.io.File("/dev/null");
                    new ProcessBuilder("setsid", "screenrecord", "--bit-rate",
                            io.github.bubbagum88.questshell.core.ScreenGrab.VIDEO_BIT_RATE, path)
                            .redirectOutput(devNull).redirectError(devNull).start();
                    // Report the start only once screenrecord is really up.
                    for (int i = 0; i < 20 && !screenrecordRunning(); i++) SystemClock.sleep(100);
                    return screenrecordRunning() ? "ok " + path : "err screenrecord did not start";
                }
                if (a.length == 3 && a[1].equals("video") && a[2].equals("stop")) {
                    if (!screenrecordRunning()) return "err not recording";
                    // SIGINT is screenrecord's own "stop and finish the file".
                    new ProcessBuilder("pkill", "-INT", "-x", "screenrecord").start().waitFor();
                    for (int i = 0; i < 50 && screenrecordRunning(); i++) SystemClock.sleep(100);
                    if (screenrecordRunning()) return "err screenrecord did not stop";
                    String path = newestBettaVideo();
                    if (path == null) return "err no video file";
                    mediaScan(path);
                    return "ok " + path;
                }
                return "err bad capture";
            }
            default:
                return "err unknown command";
        }
    }

    /**
     * Sets the system language the way Android's own Settings does: the
     * activity manager's updatePersistentConfiguration with a locale list and
     * the user-set flag. Hidden API (AOSP 10), so by reflection; the helper
     * runs as root, which holds CHANGE_CONFIGURATION.
     */
    private static void setLocale(String tag) throws Exception {
        Class<?> manager = Class.forName("android.app.ActivityManager");
        Object am = manager.getMethod("getService").invoke(null);
        Class<?> iface = Class.forName("android.app.IActivityManager");
        android.content.res.Configuration config =
                (android.content.res.Configuration) iface.getMethod("getConfiguration").invoke(am);
        config.setLocales(new android.os.LocaleList(java.util.Locale.forLanguageTag(tag)));
        config.getClass().getField("userSetLocale").setBoolean(config, true);
        iface.getMethod("updatePersistentConfiguration", android.content.res.Configuration.class).invoke(am, config);
    }

    /** The flag betta_rootd (the LineageOS image's root service) reads: "1" = on, anything else or absent = off. */
    private static final String ROOT_ACCESS = "/data/misc/betta_rootd/root_access";
    private static final String BACKLIGHT = "/sys/class/leds/lcd-backlight";

    private static String readFile(String path) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path)),
                StandardCharsets.UTF_8).trim();
    }

    private static void writeFile(String path, String value) throws Exception {
        java.nio.file.Files.write(java.nio.file.Paths.get(path), value.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean screenrecordRunning() throws Exception {
        Process p = new ProcessBuilder("pidof", "screenrecord").redirectErrorStream(true).start();
        readAll(p);
        return p.waitFor() == 0;
    }

    private static String newestBettaVideo() {
        java.io.File[] files = new java.io.File(io.github.bubbagum88.questshell.core.ScreenGrab.VIDEO_DIR).listFiles();
        java.io.File newest = null;
        if (files != null) for (java.io.File f : files) {
            if (!io.github.bubbagum88.questshell.core.ScreenGrab.isBettaVideo(f.getName())) continue;
            if (newest == null || f.getName().compareTo(newest.getName()) > 0) newest = f;
        }
        return newest == null ? null : newest.getPath();
    }

    /** Tell MediaStore about a new capture, so the Recent grid and gallery apps see it now. */
    private static void mediaScan(String path) throws Exception {
        Process p = new ProcessBuilder("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                "-d", "file://" + path).redirectErrorStream(true).start();
        readAll(p);
        p.waitFor();
    }

    private static byte[] readAll(Process p) throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = p.getInputStream().read(buf)) > 0) b.write(buf, 0, n);
        return b.toByteArray();
    }

    /** InputManager.injectInputEvent and InputEvent.setDisplayId: hidden APIs, AOSP 10. */
    private static Starter starter;

    private static Starter starter() throws Exception {
        if (starter == null) starter = new Starter();
        return starter;
    }

    /**
     * Starts an Intent on a display the way {@code am start --display} does
     * (the activity task manager's startActivityAsUser, as the shell package),
     * but with the whole Intent instead of what a command line can carry.
     */
    private static final class Starter {
        private final Object atm;
        private final Method start;

        Starter() throws Exception {
            atm = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
            Method found = null;
            for (Method m : atm.getClass().getMethods()) {
                if (m.getName().equals("startActivityAsUser") && m.getParameterTypes().length == 11) found = m;
            }
            if (found == null) throw new NoSuchMethodException("startActivityAsUser(11)");
            start = found;
        }

        String start(android.content.Intent intent, int display) throws Exception {
            android.app.ActivityOptions options = android.app.ActivityOptions.makeBasic();
            options.setLaunchDisplayId(display);
            int result = (Integer) start.invoke(atm, null, "com.android.shell", intent, intent.getType(),
                    null, null, 0, 0, null, options.toBundle(), 0);
            // Android's start results: 0 and up started or brought forward; below 0 failed.
            return (result >= 0 ? "ok " : "err ") + result;
        }
    }

    private static final class Injector {
        private final Object inputManager;
        private final Method inject;
        private final Method setDisplayId;

        Injector() throws Exception {
            Class<?> im = Class.forName("android.hardware.input.InputManager");
            inputManager = im.getMethod("getInstance").invoke(null);
            inject = im.getMethod("injectInputEvent", InputEvent.class, int.class);
            setDisplayId = InputEvent.class.getMethod("setDisplayId", int.class);
        }

        boolean inject(InputEvent ev, int display) throws Exception {
            setDisplayId.invoke(ev, display);
            return (Boolean) inject.invoke(inputManager, ev, 0);  // 0: don't wait
        }
    }
}
