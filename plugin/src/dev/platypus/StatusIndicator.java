package dev.platypus;

import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.ui.menus.WorkbenchWindowControlContribution;

/**
 * Status bar entry "Platypus"; a click opens the welcome window. The caret count lives in Multi-Caret itself.
 * Switched off by the preference "status.show" of dev.platypus.dbeaver (applies after restart).
 */
public final class StatusIndicator extends WorkbenchWindowControlContribution {
    @Override
    protected Control createControl(Composite parent) {
        Label l = new Label(parent, SWT.NONE);
        if (!Prefs.get(Prefs.STATUS, true)) {
            l.setVisible(false);
            return l;
        }
        l.setText("Platypus");
        l.setToolTipText("Platypus: click for the plug-in suite overview");
        l.addListener(SWT.MouseUp, e -> WelcomeDialog.show(l.getShell()));
        return l;
    }
}
