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
import org.eclipse.swt.widgets.Group;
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
        {"dev.olzhas.dblite", "DBeaver Lite", "", "Preferences > DBeaver Lite (Apply profile / Restore)"},
    };
    private final Button[] boxes = new Button[SUITE.length];
    private Button welcome, animate, status;

    @Override
    public void init(IWorkbench workbench) {
    }

    private static final int INDENT = 24, GAP = 8;

    private static Button check(Composite c, String text, boolean on) {
        Button b = new Button(c, SWT.CHECK);
        b.setText(text);
        b.setSelection(on);
        b.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
        return b;
    }

    private static Label wrap(Composite c, String text, int indent) {
        Label l = new Label(c, SWT.WRAP);
        l.setText(text);
        GridData d = new GridData(SWT.FILL, SWT.TOP, true, false);
        d.horizontalIndent = indent;
        d.widthHint = 200; // wrap to the page width instead of widening it
        l.setLayoutData(d);
        return l;
    }

    @Override
    protected Control createContents(Composite parent) {
        Composite c = new Composite(parent, SWT.NONE);
        GridLayout cl = new GridLayout(1, false);
        cl.marginWidth = 0;
        cl.marginHeight = 0;
        cl.verticalSpacing = GAP;
        c.setLayout(cl);
        String ver = Prefs.version();
        if (!ver.isEmpty()) {
            Label v = wrap(c, "Platypus " + ver, 0);
            v.setFont(org.eclipse.jface.resource.JFaceResources.getBannerFont());
        }
        wrap(c, "Plug-ins of the Platypus suite. Changes to \"Enabled\" apply at once; reopen the JSON Tree panel after changing it.", 0);

        Group start = new Group(c, SWT.NONE);
        start.setText("Startup");
        start.setLayout(new GridLayout(1, false));
        start.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
        welcome = check(start, "Show the welcome window at startup", Prefs.get(Prefs.WELCOME, true));
        animate = check(start, "Animate the welcome window", Prefs.get(Prefs.ANIMATE, true));
        status = check(start, "Show Platypus in the status bar (applies after restart)", Prefs.get(Prefs.STATUS, true));
        Button open = new Button(start, SWT.PUSH);
        open.setText("Open Welcome Window");
        open.addListener(SWT.Selection, e -> WelcomeDialog.show(getShell()));
        open.setLayoutData(new GridData(SWT.LEFT, SWT.TOP, false, false));

        Group suite = new Group(c, SWT.NONE);
        suite.setText("Suite plug-ins");
        GridLayout sl = new GridLayout(1, false);
        sl.verticalSpacing = GAP;
        suite.setLayout(sl);
        suite.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
        for (int i = 0; i < SUITE.length; i++) {
            String[] s = SUITE[i];
            Bundle b = Platform.getBundle(s[0]);
            if (b == null && s[0].equals("dev.olzhas.dblite")) {
                continue; // optional plug-in, listed only when installed
            }
            String state = b == null ? "not installed" : "installed " + b.getVersion();
            String title = s[1] + "  (" + state + ")";
            if (s[2].isEmpty()) {
                wrap(suite, title, 0);
            } else {
                boxes[i] = check(suite, title, InstanceScope.INSTANCE.getNode(s[0]).getBoolean("enabled", true));
                boxes[i].setEnabled(b != null);
            }
            wrap(suite, s[3], INDENT);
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
