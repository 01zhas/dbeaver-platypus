package dev.olzhas.dblite;

import java.util.List;
import java.util.Map;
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
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;

/** Window > Preferences > DBeaver Lite. Off by default: nothing changes until the user presses Apply. */
public class ProfilePage extends PreferencePage implements IWorkbenchPreferencePage {
    private static final String DBEAVER_NODE = "org.jkiss.dbeaver.core";
    private static final String OWN_NODE = "dev.olzhas.dblite";
    private static final String UNSET = "\u0000unset";

    private Table table;
    private Button apply;
    private Button restore;
    private Button diag;

    @Override public void init(IWorkbench workbench) { noDefaultAndApplyButton(); }

    @Override
    protected Control createContents(Composite parent) {
        Composite root = new Composite(parent, SWT.NONE);
        root.setLayout(new GridLayout(1, false));
        Label ver = new Label(root, SWT.NONE);
        org.osgi.framework.Bundle b = org.eclipse.core.runtime.Platform.getBundle(OWN_NODE);
        ver.setText("DBeaver Lite " + (b == null ? "" : b.getVersion().toString()));
        Label intro = new Label(root, SWT.WRAP);
        intro.setText("Large result sets freeze the window: DBeaver measures every loaded row of a new result, about 0.26 ms per row "
            + "with 20 columns (100,000 rows = 26 s). The profile loads 2000 rows first. That is only the first batch, not a limit: "
            + "press \"Fetch all rows\" (or the next-segment button) under the grid to load more, and Export data always exports every row. "
            + "You can also change the batch size in the field next to Export data. Restore puts your old values back.");
        GridData d = new GridData(SWT.FILL, SWT.TOP, true, false);
        d.widthHint = 480;
        intro.setLayoutData(d);

        table = new Table(root, SWT.BORDER | SWT.FULL_SELECTION);
        table.setHeaderVisible(true);
        table.setLinesVisible(false);
        for (String h : new String[] {"Setting", "Now", "Profile"}) {
            TableColumn c = new TableColumn(table, SWT.NONE);
            c.setText(h);
        }
        GridData td = new GridData(SWT.FILL, SWT.FILL, true, true);
        td.heightHint = 110;
        table.setLayoutData(td);

        Composite row = new Composite(root, SWT.NONE);
        row.setLayout(new GridLayout(2, false));
        apply = new Button(row, SWT.PUSH);
        apply.setText("Apply profile");
        apply.addListener(SWT.Selection, e -> applyProfile());
        restore = new Button(row, SWT.PUSH);
        restore.setText("Restore previous values");
        restore.addListener(SWT.Selection, e -> restorePrevious());
        diag = new Button(root, SWT.CHECK);
        diag.setText("Record UI freezes (over 300 ms) to dblite-diagnostics.txt in the temp folder. Takes effect after restart.");
        diag.setSelection(own().getBoolean("diag", false));
        diag.addListener(SWT.Selection, e -> { own().putBoolean("diag", diag.getSelection()); flush(own()); });
        Label diagNote = new Label(root, SWT.WRAP);
        diagNote.setText("The file holds only freeze times, Java stack frames, heap and GC numbers. No SQL, table or connection names.");
        GridData dn = new GridData(SWT.FILL, SWT.TOP, true, false);
        dn.widthHint = 480;
        diagNote.setLayoutData(dn);
        refresh();
        return root;
    }

    private IEclipsePreferences dbeaver() { return InstanceScope.INSTANCE.getNode(DBEAVER_NODE); }
    private IEclipsePreferences own() { return InstanceScope.INSTANCE.getNode(OWN_NODE); }

    private void refresh() {
        table.removeAll();
        List<Profile.Change> plan = Profile.plan(k -> dbeaver().get(k, null));
        for (Profile.Change c : plan) {
            new TableItem(table, SWT.NONE).setText(new String[] {c.label(), c.current(), c.proposed()});
        }
        if (plan.isEmpty()) new TableItem(table, SWT.NONE).setText(new String[] {"Nothing to change: settings are already light", "", ""});
        for (TableColumn c : table.getColumns()) c.pack();
        apply.setEnabled(!plan.isEmpty());
        restore.setEnabled(own().getBoolean("applied", false));
    }

    private void applyProfile() {
        IEclipsePreferences db = dbeaver();
        List<Profile.Change> plan = Profile.plan(k -> db.get(k, null));
        Map<String, String> before = Profile.apply(plan, k -> db.get(k, null), db::put);
        IEclipsePreferences me = own();
        // keep the oldest snapshot if the profile is applied twice
        if (!me.getBoolean("applied", false)) {
            for (Map.Entry<String, String> e : before.entrySet()) me.put("before." + e.getKey(), e.getValue() == null ? UNSET : e.getValue());
        } else {
            for (Map.Entry<String, String> e : before.entrySet()) {
                if (me.get("before." + e.getKey(), null) == null) me.put("before." + e.getKey(), e.getValue() == null ? UNSET : e.getValue());
            }
        }
        me.putBoolean("applied", true);
        flush(db, me);
        refresh();
    }

    private void restorePrevious() {
        IEclipsePreferences db = dbeaver(), me = own();
        try {
            for (String key : me.keys()) {
                if (!key.startsWith("before.")) continue;
                String name = key.substring("before.".length());
                String old = me.get(key, UNSET);
                if (UNSET.equals(old)) db.remove(name); else db.put(name, old);
                me.remove(key);
            }
        } catch (org.osgi.service.prefs.BackingStoreException e) {
            setErrorMessage("Could not read saved values: " + e.getMessage());
            return;
        }
        me.putBoolean("applied", false);
        flush(db, me);
        refresh();
    }

    private void flush(IEclipsePreferences... nodes) {
        try { for (IEclipsePreferences n : nodes) n.flush(); }
        catch (org.osgi.service.prefs.BackingStoreException e) { setErrorMessage("Could not save: " + e.getMessage()); }
    }
}
