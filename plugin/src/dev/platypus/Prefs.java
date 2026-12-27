package dev.platypus;

import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;

/** Platypus's own settings (node dev.platypus.dbeaver). */
final class Prefs {
    static final String NODE = "dev.platypus.dbeaver";
    static final String WELCOME = "welcome.show";       // show the welcome window at startup (until closed once with the box cleared)
    static final String SEEN = "welcome.seenVersion";   // last Platypus version whose welcome was shown
    static final String STATUS = "status.show";
    static final String ANIMATE = "welcome.animate";

    /** Installed Platypus version (major.minor.micro of the bundle), or "" when run stand-alone. */
    static String version() {
        try {
            org.osgi.framework.Bundle b = org.eclipse.core.runtime.Platform.getBundle(NODE);
            if (b == null) {
                return "";
            }
            org.osgi.framework.Version v = b.getVersion();
            return v.getMajor() + "." + v.getMinor() + "." + v.getMicro();
        } catch (Throwable e) {
            return ""; // no OSGi (stand-alone preview)
        }
    }

    static IEclipsePreferences node() {
        return InstanceScope.INSTANCE.getNode(NODE);
    }

    static IEclipsePreferences nodeFor(String bundle) {
        return InstanceScope.INSTANCE.getNode(bundle);
    }

    static boolean get(String key, boolean def) {
        try {
            return node().getBoolean(key, def);
        } catch (Throwable e) {
            return def; // no preference service (stand-alone preview)
        }
    }

    static void put(String key, boolean v) {
        IEclipsePreferences n = node();
        n.putBoolean(key, v);
        flush(n);
    }

    static void flush(IEclipsePreferences n) {
        try {
            n.flush();
        } catch (org.osgi.service.prefs.BackingStoreException e) {
            // preferences stay in memory for this session
        }
    }

    private Prefs() { }
}
