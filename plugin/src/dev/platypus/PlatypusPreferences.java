package dev.platypus;

import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.jface.preference.PreferencePage;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;
import org.osgi.framework.Bundle;

/**
 * Preferences > Platypus: the suite plug-ins in one place. A plug-in that has a switch of its own gets an "Enabled" box here
 * (the box writes the plug-in's own preference "enabled" in its own node, so the plug-in works the same without Platypus).
 * The others are listed with their installed version and where their own settings are.
 */
public final class PlatypusPreferences extends PreferencePage implements IWorkbenchPreferencePage {
    /** bundle id, name, whether the plug-in honours an "enabled" preference, where its own settings are */
    private static final String[][] SUITE = {
        {"dev.sqlghost.dbeaver", "SQL Ghost Text", "", "Preferences > SQL Ghost Text (choose Native DBeaver completion to turn it off)"},
        {"dev.dataprofiler.dbeaver", "Data Profiler", "", "Result panel Data Profiler; no off switch yet: Help > Installed Software > Uninstall"},
        {"com.abapblog.verticaltabs", "Workspace Tabs", "", "Window > Show View > Workspace Tabs; no off switch yet: Help > Installed Software > Uninstall"},
        {"dev.multicaret.dbeaver", "Multi-Caret", "y", "Keys: Preferences > Keys > Multi-Caret"},
        {"dev.jsontools.dbeaver", "JSON Tools", "y", "Result panel JSON Tree"},
        {"org.jkiss.dbeaver.data.office", "Office Support (Excel)", "", "DBeaver's own extension: Export data > XLSX"},
    };
    private final Button[] boxes = new Button[SUITE.length];
    private Button welcome, animate, status;

    @Override
    public void init(IWorkbench workbench) {
    }

    @Override
    protected Control createContents(Composite parent) {
        Composite c = new Composite(parent, SWT.NONE);
        c.setLayout(new GridLayout(2, false));
        Label intro = new Label(c, SWT.WRAP);
        intro.setText("Plug-ins of the Platypus suite. \"Enabled\" applies at once; reopen the JSON Tree panel after changing it.");
        intro.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1));
        welcome = new Button(c, SWT.CHECK);
        welcome.setText("Show the welcome window at startup");
        welcome.setSelection(Prefs.get(Prefs.WELCOME, true));
        welcome.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1));
        animate = new Button(c, SWT.CHECK);
        animate.setText("Animate the welcome window");
        animate.setSelection(Prefs.get(Prefs.ANIMATE, true));
        animate.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1));
        status = new Button(c, SWT.CHECK);
        status.setText("Show Platypus in the status bar (applies after restart)");
        status.setSelection(Prefs.get(Prefs.STATUS, true));
        status.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1));
        Button open = new Button(c, SWT.PUSH);
        open.setText("Open Welcome window");
        open.addListener(SWT.Selection, e -> WelcomeDialog.show(getShell()));
        open.setLayoutData(new GridData(SWT.LEFT, SWT.TOP, false, false, 2, 1));
        for (int i = 0; i < SUITE.length; i++) {
            String[] s = SUITE[i];
            Bundle b = Platform.getBundle(s[0]);
            String state = b == null ? "not installed" : "installed " + b.getVersion();
            if (s[2].isEmpty()) {
                Label l = new Label(c, SWT.NONE);
                l.setText("●");
            } else {
                boxes[i] = new Button(c, SWT.CHECK);
                boxes[i].setText("Enabled");
                boxes[i].setEnabled(b != null);
                boxes[i].setSelection(InstanceScope.INSTANCE.getNode(s[0]).getBoolean("enabled", true));
            }
            Label name = new Label(c, SWT.WRAP);
            name.setText(s[1] + "   (" + state + ")\n" + s[3]);
        }
        return c;
    }

    @Override
    public boolean performOk() {
        Prefs.put(Prefs.WELCOME, welcome.getSelection());
        Prefs.put(Prefs.ANIMATE, animate.getSelection());
        Prefs.put(Prefs.STATUS, status.getSelection());
        for (int i = 0; i < SUITE.length; i++) {
            if (boxes[i] != null && !boxes[i].isDisposed()) {
                IEclipsePreferences n = InstanceScope.INSTANCE.getNode(SUITE[i][0]);
                n.putBoolean("enabled", boxes[i].getSelection());
                try {
                    n.flush();
                } catch (org.osgi.service.prefs.BackingStoreException e) {
                    return false;
                }
            }
        }
        return true;
    }
}
