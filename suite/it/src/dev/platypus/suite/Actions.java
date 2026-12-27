package dev.platypus.suite;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.eclipse.core.commands.Command;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.text.IDocument;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.commands.ICommandService;
import org.eclipse.ui.handlers.IHandlerService;
import org.eclipse.ui.ide.IDE;
import org.jkiss.dbeaver.ui.controls.resultset.ResultSetViewer;
import org.jkiss.dbeaver.ui.editors.sql.SQLEditor;

/**
 * User actions in a real DBeaver with a real PostgreSQL (seeded by the runner): run a query, profile it, browse JSON, find
 * objects with Everything, type and get Ghost suggestions, drive Multi-Caret with the real key bindings. Real key presses
 * come from xdotool on the Xvfb display, so key bindings and focus are the user's path, not a direct call.
 */
final class Actions {
    private final Display display = Display.getDefault();
    private final IWorkbenchPage page;
    private SQLEditor editor;
    private ResultSetViewer viewer;

    Actions(IWorkbenchPage page) {
        this.page = page;
    }

    // ---------------------------------------------------------------- helpers

    void pump(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (!display.readAndDispatch()) {
                display.sleep();
            }
        }
    }

    boolean waitFor(BooleanSupplier c, long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (c.getAsBoolean()) {
                return true;
            }
            pump(100);
        }
        return c.getAsBoolean();
    }

    private void xdo(String... args) throws Exception {
        List<String> cmd = new ArrayList<>(List.of("xdotool"));
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).inheritIO().start();
        while (p.isAlive()) {
            pump(50);
        }
    }

    private void typeKeys(String text) throws Exception {
        xdo("type", "--delay", "60", text);
    }

    private void focus(Control c) {
        Shell s = c.getShell();
        s.forceActive();
        s.setActive();
        c.forceFocus();
        pump(300);
    }

    private static List<Control> find(Control root, Predicate<Control> p) {
        List<Control> out = new ArrayList<>();
        if (root.isDisposed()) {
            return out;
        }
        if (p.test(root)) {
            out.add(root);
        }
        if (root instanceof Composite c) {
            for (Control ch : c.getChildren()) {
                out.addAll(find(ch, p));
            }
        }
        return out;
    }

    private StyledText text() {
        return (StyledText) editor.getTextViewer().getTextWidget();
    }

    private IDocument doc() {
        return editor.getTextViewer().getDocument();
    }

    // ---------------------------------------------------------------- scenarios

    /** Opens a seeded script (bound to the PostgreSQL connection) in the SQL editor. */
    String open(String script) throws Exception {
        IProject p = ResourcesPlugin.getWorkspace().getRoot().getProject("General");
        p.refreshLocal(IResource.DEPTH_INFINITE, null);
        IFile f = p.getFile("Scripts/" + script);
        if (!f.exists()) {
            throw new IllegalStateException("missing " + f.getFullPath());
        }
        IEditorPart part = IDE.openEditor(page, f, true);
        pump(1500);
        editor = (SQLEditor) part;
        viewer = null;
        return script + " in " + editor.getClass().getSimpleName();
    }

    /** Runs the script's statement (Ctrl+Enter path) and waits for rows; connects on the way. */
    String run(int minRows) throws Exception {
        if (editor.getDataSourceContainer() == null) {
            throw new IllegalStateException("script has no connection");
        }
        editor.processSQL(false, false);
        boolean ok = waitFor(() -> editor.getResultSetController() != null
            && editor.getResultSetController().getModel().getRowCount() >= minRows
            && !editor.getResultSetController().isRefreshInProgress(), 90000);
        if (!ok) {
            throw new IllegalStateException("no result rows");
        }
        viewer = (ResultSetViewer) editor.getResultSetController();
        pump(500);
        return viewer.getModel().getRowCount() + " rows";
    }

    private CTabFolder dpTabs() {
        return (CTabFolder) find(viewer.getControl().getShell(), c -> c instanceof CTabFolder f && !f.isDisposed() && f.isVisible()
            && f.getItemCount() >= 2 && f.getItem(0).getText().equals("Summary")).stream().findFirst().orElse(null);
    }

    String dpSummary() {
        if (!viewer.activatePanel("dev.dataprofiler.panel", true, true)) {
            return null;
        }
        pump(1500);
        CTabFolder tabs = dpTabs();
        if (tabs == null) {
            return null;
        }
        // The summary lists every column of the grid with NULL and distinct counts, computed from the loaded rows.
        boolean has = waitFor(() -> find(tabs, c -> c instanceof Table t && t.getItemCount() >= 4).stream()
            .anyMatch(c -> {
                Table t = (Table) c;
                for (TableItem i : t.getItems()) {
                    if ("city".equals(i.getText(0))) {
                        return true;
                    }
                }
                return false;
            }), 15000);
        return has ? "Summary lists the grid columns (tabs: " + tabNames(tabs) + ")" : null;
    }

    private String tabNames(CTabFolder f) {
        StringBuilder b = new StringBuilder();
        for (var i : f.getItems()) {
            b.append(i.getText()).append('/');
        }
        return b.toString();
    }

    String dpTab(String name) {
        if (dpTabs() == null) {
            dpSummary();
        }
        CTabFolder tabs = dpTabs();
        if (tabs == null) {
            return null;
        }
        for (var i : tabs.getItems()) {
            if (i.getText().equals(name)) {
                tabs.setSelection(i);
                Event();
                pump(1500);
                Control c = i.getControl();
                boolean ok = tabs.getSelection() == i && c != null && c.isVisible() && c.getBounds().width > 0 && c.getBounds().height > 0;
                if (!ok) {
                    throw new IllegalStateException(name + " tab: selected=" + (tabs.getSelection() == i) + " control=" + c + " visible="
                        + (c != null && c.isVisible()) + " bounds=" + (c == null ? null : c.getBounds()));
                }
                return name + " tab shows " + c.getBounds().width + "x" + c.getBounds().height;
            }
        }
        return null;
    }

    private void Event() {
        CTabFolder tabs = dpTabs();
        org.eclipse.swt.widgets.Event e = new org.eclipse.swt.widgets.Event();
        e.item = tabs.getSelection();
        e.widget = tabs;
        tabs.notifyListeners(org.eclipse.swt.SWT.Selection, e);
    }

    private Shell shell(String titlePart, long ms) {
        Shell[] found = new Shell[1];
        waitFor(() -> {
            for (Shell sh : display.getShells()) {
                if (!sh.isDisposed() && sh.isVisible() && sh.getText().contains(titlePart)) {
                    found[0] = sh;
                    return true;
                }
            }
            return false;
        }, ms);
        if (found[0] == null) {
            StringBuilder b = new StringBuilder();
            for (Shell sh : display.getShells()) {
                b.append('[').append(sh.getText()).append(']');
            }
            throw new IllegalStateException("no dialog '" + titlePart + "'; shells: " + b);
        }
        return found[0];
    }

    private void click(Shell sh, String label) {
        var b = find(sh, c -> c instanceof org.eclipse.swt.widgets.Button x && x.getText().replace("&", "").equals(label)).stream().findFirst();
        if (b.isEmpty()) {
            throw new IllegalStateException("no button " + label + " in " + sh.getText());
        }
        // asynchronous: a button may open a modal dialog whose own event loop would otherwise swallow this call
        Control button = b.get();
        display.asyncExec(() -> {
            if (!button.isDisposed()) {
                button.notifyListeners(org.eclipse.swt.SWT.Selection, new org.eclipse.swt.widgets.Event());
            }
        });
        pump(900);
    }

    private final java.util.Set<Shell> handled = new java.util.HashSet<>();
    private volatile boolean driving;
    private final List<String> driveLog = new ArrayList<>();

    private boolean hasButton(Shell sh, String label) {
        return !find(sh, c -> c instanceof org.eclipse.swt.widgets.Button x && x.getText().replace("&", "").equals(label)).isEmpty();
    }

    private void press(Shell sh, String label) {
        find(sh, c -> c instanceof org.eclipse.swt.widgets.Button x && x.getText().replace("&", "").equals(label)).stream().findFirst()
            .ifPresent(b -> b.notifyListeners(org.eclipse.swt.SWT.Selection, new org.eclipse.swt.widgets.Event()));
    }

    /**
     * Modal dialogs run their own event loop inside the call that opened them, so a scenario cannot wait for them in line.
     * This timer-driven "user" answers the dashboard dialogs while the loops run: one tick every 300 ms, each dialog once.
     */
    private void dashboardUser() {
        if (!driving || display.isDisposed()) {
            return;
        }
        for (Shell sh : display.getShells()) {
            if (sh.isDisposed() || !sh.isVisible() || handled.contains(sh)) {
                continue;
            }
            String t = sh.getText();
            if (t.equals("Dashboards") && find(sh, c -> c instanceof org.eclipse.swt.widgets.Text).size() > 0
                && !hasButton(sh, "Add here") && !hasButton(sh, "Open")) { // the name prompt of "New..."
                handled.add(sh);
                driveLog.add("name prompt");
                find(sh, c -> c instanceof org.eclipse.swt.widgets.Text).forEach(c -> ((org.eclipse.swt.widgets.Text) c).setText("Suite board"));
                press(sh, "OK");
            } else if (t.equals("Add the query to a dashboard")) {
                boolean empty = find(sh, c -> c instanceof org.eclipse.swt.widgets.List l && l.getItemCount() > 0).isEmpty();
                handled.add(sh);
                if (empty) {
                    driveLog.add("pick: New");
                    handled.remove(sh); // come back after the name prompt closed, then press Add here
                    display.asyncExec(() -> press(sh, "New\u2026"));
                    handled.add(sh);
                    display.timerExec(1500, () -> { handled.remove(sh); });
                } else {
                    driveLog.add("pick: Add here");
                    display.asyncExec(() -> press(sh, "Add here"));
                }
            } else if (t.equals("Add widget")) {
                handled.add(sh);
                driveLog.add("widget dialog: Add");
                find(sh, c -> c instanceof org.eclipse.swt.widgets.Text x && (x.getStyle() & org.eclipse.swt.SWT.MULTI) == 0 && x.getEditable() && x.getText().isEmpty())
                    .stream().findFirst().ifPresent(c -> ((org.eclipse.swt.widgets.Text) c).setText("Sales by id"));
                display.asyncExec(() -> press(sh, "Add"));
            } else if (!t.isEmpty() && hasButton(sh, "OK") && hasButton(sh, "Cancel") && !t.equals("Dashboards")
                && !t.startsWith("DBeaver") && sh.getParent() != null) {
                handled.add(sh);
                driveLog.add("dialog '" + t + "': OK");
                display.asyncExec(() -> press(sh, "OK"));
            }
        }
        display.timerExec(300, this::dashboardUser);
    }

    /** "Add query to dashboard...", a new dashboard, the widget dialog, and the dashboard opens with the widget. */
    String dashboardAddQuery() throws Exception {
        text().setSelection(0);
        focus(text());
        handled.clear();
        driveLog.clear();
        driving = true;
        display.timerExec(300, this::dashboardUser);
        boolean[] done = new boolean[1];
        display.asyncExec(() -> {
            try {
                page.getWorkbenchWindow().getService(IHandlerService.class).executeCommand("dev.dataprofiler.dashboards.addQuery", null);
            } catch (Exception e) {
                driveLog.add("command failed: " + e);
            }
            done[0] = true;
        });
        boolean finished = waitFor(() -> done[0], 60000);
        driving = false;
        boolean opened = finished && waitFor(() -> page.getActiveEditor() != null && page.getActiveEditor().getClass().getName().contains("Dashboard"), 20000);
        if (!opened) {
            throw new IllegalStateException("dashboard did not open; steps: " + driveLog + "; command finished: " + finished + "; active: " + page.getActiveEditor());
        }
        return "dashboard '" + page.getActiveEditor().getTitle() + "' opened with the saved query; steps " + driveLog;
    }

    String jsonTree() {
        if (!viewer.activatePanel("dev.jsontools.panel", true, true)) {
            return null;
        }
        pump(1500);
        // the panel shows the JSON value of the selected cell as a tree; the root has the keys of the object
        boolean ok = waitFor(() -> find(viewer.getControl().getShell(), c -> c instanceof Tree t && t.isVisible() && t.getItemCount() > 0)
            .stream().anyMatch(c -> treeHas((Tree) c, "customer")), 15000);
        return ok ? "tree shows key customer" : null;
    }


    /** Both panels on one JSON result: JSON Tools shows the tree, Data Profiler lists the JSON column, and switching back keeps the tree. */
    String jsonThenProfile() throws Exception {
        if (jsonTree() == null) {
            return null;
        }
        if (!viewer.activatePanel("dev.dataprofiler.panel", true, true)) {
            return null;
        }
        pump(1500);
        CTabFolder tabs = dpTabs();
        boolean listed = tabs != null && waitFor(() -> find(tabs, c -> c instanceof Table t).stream().anyMatch(c -> {
            for (TableItem i : ((Table) c).getItems()) {
                if ("doc".equals(i.getText(0))) {
                    return true;
                }
            }
            return false;
        }), 15000);
        return listed && jsonTree() != null ? "profile lists column doc; JSON tree still shows customer after switching back" : null;
    }

    /** A script moved into a Vertical Tabs folder: the tab view lists it and Ghost still completes in that editor. */
    String scriptInFolderGetsGhost() throws Exception {
        IProject p = ResourcesPlugin.getWorkspace().getRoot().getProject("General");
        org.eclipse.core.resources.IFolder dir = p.getFolder("Scripts/Cross");
        if (!dir.exists()) {
            dir.create(true, true, null);
        }
        IFile moved = dir.getFile("moved.sql");
        if (!moved.exists()) {
            p.getFile("Scripts/blank.sql").move(moved.getFullPath(), true, null);
        }
        p.refreshLocal(IResource.DEPTH_INFINITE, null);
        pump(1500);
        IEditorPart part = IDE.openEditor(page, moved, true);
        pump(1500);
        editor = (SQLEditor) part;
        viewer = null;
        String ghost = ghostTyping("select * from dp_sa", "les");
        org.eclipse.ui.IViewPart v = page.showView("com.abapblog.verticaltabs.view");
        if (v == null) {
            return null;
        }
        Control root = page.getWorkbenchWindow().getShell();
        boolean listed = waitFor(() -> find(root, c -> c instanceof Tree t && t.isVisible() && expandAndHas(t.getItems(), "Cross (1)")).size() > 0, 10000);
        if (!listed) {
            StringBuilder dump = new StringBuilder("folder Cross (1) not in any tree; trees: ");
            for (Control c : find(root, x -> x instanceof Tree)) {
                Tree t = (Tree) c;
                dump.append("[visible=").append(t.isVisible());
                for (TreeItem i : t.getItems()) {
                    dump.append(' ').append(i.getText().replace('\t', '|'));
                }
                dump.append("] ");
            }
            throw new IllegalStateException(dump.toString());
        }
        return listed ? "Vertical Tabs shows folder Cross (1) with the moved script, Ghost: " + ghost : null;
    }

    private boolean expandAndHas(TreeItem[] items, String key) {
        for (TreeItem i : items) {
            if (i.getText().contains(key)) {
                return true;
            }
            if (i.getItemCount() > 0) {
                i.setExpanded(true);
                if (expandAndHas(i.getItems(), key)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean treeHas(Tree t, String key) {
        for (TreeItem i : t.getItems()) {
            if (i.getText().contains(key) || (i.getItemCount() > 0 && i.getExpanded() && walk(i, key))) {
                return true;
            }
        }
        return false;
    }

    private boolean walk(TreeItem p, String key) {
        for (TreeItem i : p.getItems()) {
            if (i.getText().contains(key) || walk(i, key)) {
                return true;
            }
        }
        return false;
    }

    /** Double Shift opens Everything; typing a table name lists it from the connected database. */
    String everything(String typed, String expect) throws Exception {
        focus(text());
        xdo("key", "shift", "shift");
        // xdotool sends both taps in one call, quick enough for the double-Shift trigger
        pump(800);
        Shell popup = null;
        for (Shell s : display.getShells()) {
            if (!s.isDisposed() && s.isVisible() && !find(s, c -> c instanceof Table).isEmpty() && s != PlatformUI.getWorkbench().getActiveWorkbenchWindow().getShell()
                && s.getText().isEmpty()) {
                popup = s;
            }
        }
        if (popup == null) {
            return null;
        }
        typeKeys(typed);
        Shell p = popup;
        boolean found = waitFor(() -> find(p, c -> c instanceof Table t && t.getItemCount() > 0).stream().anyMatch(c -> {
            for (TableItem i : ((Table) c).getItems()) {
                if (i.getText(0).contains(expect)) {
                    return true;
                }
            }
            return false;
        }), 20000);
        xdo("key", "Escape");
        pump(500);
        return found ? "Everything found " + expect + " after typing " + typed : null;
    }

    /** Types a query start with real key presses; Ghost must offer a suggestion (inline text or its picker). */
    String ghostTyping(String typed, String expectContains) throws Exception {
        doc().set("");
        focus(text());
        typeKeys(typed);
        Object addIn = ghost();
        String seen = null;
        long end = System.currentTimeMillis() + 30000;
        while (System.currentTimeMillis() < end && (seen == null || !seen.contains(expectContains))) {
            pump(200);
            seen = ghostState(addIn);
        }
        if (seen == null || !seen.contains(expectContains)) {
            throw new IllegalStateException("Ghost state after typing: " + seen);
        }
        return seen;
    }

    private Object ghost() throws Exception {
        Class<?> c = Platform.getBundle("dev.sqlghost.dbeaver").loadClass("dev.sqlghost.GhostTextAddIn");
        Object a = editor.findAddIn((Class) c);
        if (a == null) {
            throw new IllegalStateException("Ghost add-in not attached to the editor");
        }
        return a;
    }

    private String ghostState(Object addIn) throws Exception {
        StringBuilder b = new StringBuilder();
        Object preview = field(addIn, "preview");
        if (preview != null) {
            java.lang.reflect.Method cm = preview.getClass().getDeclaredMethod("choice");
            cm.setAccessible(true);
            Object choice = cm.invoke(preview);
            java.lang.reflect.Method m = choice.getClass().getDeclaredMethod("suffix");
            m.setAccessible(true);
            b.append("inline: ").append(m.invoke(choice));
        }
        Object picker = field(addIn, "picker");
        if (picker != null) {
            b.append(" picker open");
        }
        return b.length() == 0 ? null : b.toString();
    }

    private Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Real key bindings: Ctrl+Shift+Alt+D twice selects the next two "foo", typing replaces all three. */
    String multiCaretKeys() throws Exception {
        doc().set("foo and foo and foo");
        text().setSelection(0, 3);
        focus(text());
        xdo("key", "ctrl+shift+alt+d");
        pump(400);
        xdo("key", "ctrl+shift+alt+d");
        pump(400);
        typeKeys("bar");
        pump(500);
        String t = doc().get();
        if (!t.equals("bar and bar and bar")) {
            throw new IllegalStateException("text was: " + t);
        }
        return t;
    }

    Command unused(ICommandService s) {
        return null;
    }
}
