package dev.platypus;

import java.util.concurrent.TimeUnit;

/**
 * Whether the user asked the system to reduce motion. SWT has no API for it, so on Linux (GNOME) and macOS the setting is
 * read once, off the UI thread, from the platform's own preference store. Windows and other desktops: only the
 * Platypus setting (Preferences > Platypus) and -Dplatypus.noanim apply.
 */
final class Motion {
    private static volatile Boolean reduced;

    static void probeAsync() {
        if (reduced != null) {
            return;
        }
        Thread t = new Thread(() -> reduced = probe(), "Platypus motion probe");
        t.setDaemon(true);
        t.start();
    }

    /** True when the welcome window must not animate. */
    static boolean off() {
        return !Prefs.get(Prefs.ANIMATE, true) || System.getProperty("platypus.noanim") != null || Boolean.TRUE.equals(reduced);
    }

    private static boolean probe() {
        String os = System.getProperty("os.name", "").toLowerCase();
        try {
            if (os.contains("linux")) {
                return run("gsettings", "get", "org.gnome.desktop.interface", "enable-animations").trim().equals("false");
            }
            if (os.contains("mac")) {
                return run("defaults", "read", "com.apple.universalaccess", "reduceMotion").trim().equals("1");
            }
        } catch (Exception e) {
            // no such tool or key: assume motion is allowed
        }
        return false;
    }

    private static String run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        if (!p.waitFor(1, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            return "";
        }
        return new String(p.getInputStream().readAllBytes());
    }

    private Motion() { }
}
