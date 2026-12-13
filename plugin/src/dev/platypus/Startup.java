package dev.platypus;

import org.eclipse.core.runtime.Platform;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IStartup;
import org.osgi.framework.Bundle;

/** Shows the welcome window once per Platypus version, after the workbench is up and no other welcome window is open. */
public final class Startup implements IStartup {
    @Override
    public void earlyStartup() {
        Bundle self = Platform.getBundle(Prefs.NODE);
        String version = self == null ? "" : self.getVersion().toString();
        if (!Prefs.get(Prefs.WELCOME, true) || version.equals(Prefs.node().get(Prefs.SEEN, ""))) {
            return;
        }
        Motion.probeAsync();
        Display d = Display.getDefault();
        d.asyncExec(() -> attempt(d, version, 0));
    }

    private static void attempt(Display d, String version, int tries) {
        d.timerExec(tries == 0 ? 2500 : 3000, () -> {
            Shell active = d.getActiveShell();
            boolean otherWelcome = false;
            for (Shell s : d.getShells()) {
                if (s.isVisible() && s.getText() != null && s.getText().contains("SQL Ghost Text")) {
                    otherWelcome = true; // do not stack on top of the SQL Ghost Text welcome
                }
            }
            if (otherWelcome && tries < 6) {
                attempt(d, version, tries + 1);
                return;
            }
            Shell main = active != null ? active : (d.getShells().length > 0 ? d.getShells()[0] : null);
            if (main != null) {
                org.osgi.service.prefs.Preferences n = Prefs.node();
                n.put(Prefs.SEEN, version);
                Prefs.flush(Prefs.node());
                WelcomeDialog.show(main);
            }
        });
    }
}
