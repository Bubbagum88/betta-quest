package io.github.bubbagum88.questshell.core;

/**
 * A parsed shell route and its kind — Betta's own navigation vocabulary.
 *
 * <p>From Betta's shell-behaviour spec 44: the stock shell runs one shared
 * navigation router that parses {@code systemux://<destination>/<path>} URIs,
 * and a control layer splits an incoming request by <em>kind</em> — Launch,
 * Dialog, Guardian — before routing. This is the pure parse-and-classify half
 * of that, so Betta routes its own screens instead of handing a
 * {@code systemux://} link to Meta's VrShell ({@link MetaShell}). Destinations
 * are the well-known catalog described by spec 40.
 *
 * <p>Pure logic, no Android, so it is unit-tested ({@code RouteTest}). The
 * executor that acts on a route (open a screen, show a {@link SystemDialog},
 * launch an app) is a separate, thin layer a feature or the panel service
 * wires up; this only decides <em>what</em> a route means.
 *
 * <p>Betta keeps the route vocabulary as-is for interop but is scheme-
 * agnostic: {@code betta://} and {@code systemux://} parse the same, and a
 * bare destination ({@code "library"}) is accepted too.
 */
public final class Route {

    /** The kind of thing a route asks for — the spec-44 ShellControl split. */
    public enum Kind {
        /** Open a Betta shell screen (library, settings, quick_settings, …). */
        SHELL,
        /** Show a system dialog ({@code .../dialog/<name>}). */
        DIALOG,
        /** A Guardian (boundary) request ({@code .../guardian/…}). */
        GUARDIAN,
        /** Launch an app window, e.g. a {@code vrdesktop://} reprojected app. */
        LAUNCH,
        /** Not a route we understand. */
        UNKNOWN
    }

    private final String scheme;      // "systemux", "betta", "vrdesktop", or "" for a bare destination
    private final String destination; // first path/authority segment, e.g. "library", "dialog"
    private final String path;        // the rest after the destination, no leading slash, query stripped
    private final String raw;

    private Route(String scheme, String destination, String path, String raw) {
        this.scheme = scheme;
        this.destination = destination;
        this.path = path;
        this.raw = raw;
    }

    /**
     * Parses a route string. Never throws; an unparseable or empty input
     * yields a {@link Kind#UNKNOWN} route. Parsed by hand (not java.net.URI)
     * because destinations such as {@code quick_settings} contain an
     * underscore, which URI rejects as a host.
     */
    public static Route parse(String input) {
        if (input == null) return new Route("", "", "", "");
        String s = input.trim();
        if (s.isEmpty()) return new Route("", "", "", input);

        String scheme = "";
        String rest = s;
        int sep = s.indexOf("://");
        if (sep >= 0) {
            scheme = s.substring(0, sep).toLowerCase();
            rest = s.substring(sep + 3);
        }
        // Drop a query or fragment.
        int q = indexOfAny(rest, '?', '#');
        if (q >= 0) rest = rest.substring(0, q);
        // Trim slashes and split destination / path.
        while (rest.startsWith("/")) rest = rest.substring(1);
        while (rest.endsWith("/")) rest = rest.substring(0, rest.length() - 1);

        String destination;
        String path;
        int slash = rest.indexOf('/');
        if (slash < 0) {
            destination = rest;
            path = "";
        } else {
            destination = rest.substring(0, slash);
            path = rest.substring(slash + 1);
        }
        return new Route(scheme, destination.toLowerCase(), path, input);
    }

    private static int indexOfAny(String s, char a, char b) {
        int ia = s.indexOf(a);
        int ib = s.indexOf(b);
        if (ia < 0) return ib;
        if (ib < 0) return ia;
        return Math.min(ia, ib);
    }

    /** What kind of request this route is (spec 44's ShellControl split). */
    public Kind kind() {
        if ("vrdesktop".equals(scheme)) return Kind.LAUNCH;   // a reprojected 2D app (spec 43)
        if (destination.isEmpty()) return Kind.UNKNOWN;
        switch (destination) {
            case "dialog":   return Kind.DIALOG;
            case "guardian": return Kind.GUARDIAN;
            default:         return Kind.SHELL;
        }
    }

    /** The scheme ({@code systemux}, {@code betta}, {@code vrdesktop}), or "" for a bare destination. */
    public String scheme() { return scheme; }

    /** The destination segment, e.g. {@code library}, {@code quick_settings}, {@code dialog}. */
    public String destination() { return destination; }

    /** The path after the destination (no leading slash, query stripped), or "". */
    public String path() { return path; }

    /**
     * For a {@link Kind#DIALOG} route, the dialog name — the path after
     * {@code dialog/}, e.g. {@code exit} or
     * {@code app_launch_blocked_controller_required}; "" if none.
     */
    public String dialogName() {
        return kind() == Kind.DIALOG ? path : "";
    }

    /** The original, untouched input. */
    public String raw() { return raw; }

    @Override public String toString() {
        return "Route{" + kind() + " " + scheme + "://" + destination
                + (path.isEmpty() ? "" : "/" + path) + "}";
    }
}
