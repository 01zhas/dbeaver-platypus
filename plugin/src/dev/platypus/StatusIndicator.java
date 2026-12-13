package dev.platypus;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.ui.menus.WorkbenchWindowControlContribution;

/**
 * Status bar entry: "Platypus" normally, "N carets" while the focused editor has several selections (Multi-Caret).
 * Click opens the welcome window. Polls twice a second while the window is open, only reads the focused control.
 * Switched off by the preference "status.show" of dev.platypus.dbeaver.
 */
public final class StatusIndicator extends WorkbenchWindowControlContribution {
    @Override
    protected Control createControl(Composite parent) {
        Label l = new Label(parent, SWT.NONE);
        if (!Prefs.get(Prefs.STATUS, true)) {
            l.setVisible(false);
            return l;
        }
        l.setText("◆ Platypus");
        l.setToolTipText("Platypus: click for the plug-in suite overview");
        l.addListener(SWT.MouseUp, e -> WelcomeDialog.show(l.getShell()));
        Display d = l.getDisplay();
        Runnable r = new Runnable() {
            @Override
            public void run() {
                if (l.isDisposed()) {
                    return;
                }
                String text = "◆ Platypus";
                Control f = d.getFocusControl();
                if (f instanceof StyledText st && !st.isDisposed()) {
                    int n = st.getSelectionRanges().length / 2;
                    if (n > 1) {
                        text = "◆ " + n + " carets";
                    }
                }
                if (!text.equals(l.getText())) {
                    l.setText(text);
                    l.getParent().layout(true);
                }
                d.timerExec(500, this);
            }
        };
        d.timerExec(500, r);
        return l;
    }
}
