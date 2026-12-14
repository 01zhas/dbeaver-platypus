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
        d.asyncExec(() -> attempt(d, version));
    }

    private static void attempt(Display d, String version) {
        d.timerExec(3000, () -> {
            if (org.eclipse.ui.PlatformUI.getWorkbench().isStarting()) {
                attempt(d, version); // the workbench is still starting: do not compete with it for the UI thread
                return;
            }
            for (Shell s : d.getShells()) {
                if (s.isVisible() && s.getText() != null && s.getText().contains("SQL Ghost Text")) {
                    attempt(d, version); // keep waiting until the SQL Ghost Text welcome is closed
                    return;
                }
            }
            Shell main = null;
            org.eclipse.ui.IWorkbenchWindow w = org.eclipse.ui.PlatformUI.getWorkbench().getActiveWorkbenchWindow();
            if (w != null) {
                main = w.getShell(); // parent is the workbench, so closing another dialog never closes this one
            }
            if (main == null) {
                attempt(d, version);
                return;
            }
            Prefs.node().put(Prefs.SEEN, version); // marked seen only when it is really shown
            Prefs.flush(Prefs.node());
            WelcomeDialog.show(main);
        });
    }
}
