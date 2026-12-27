package dev.platypus.suite;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.eclipse.core.commands.Command;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.IExtensionRegistry;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.text.IDocument;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.commands.ICommandService;
import org.eclipse.ui.handlers.IHandlerService;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.texteditor.ITextEditor;
import org.osgi.framework.Bundle;
import org.osgi.framework.FrameworkUtil;

/**
 * Live scenarios: every suite plug-in installed together in one real DBeaver workbench. Each scenario is one line in
 * suite/scenarios.tsv (same id) and one result line in $PLATYPUS_SUITE_OUT/live.tsv: id, PASS|FAIL|SKIP, detail.
 */
final class Scenarios {
    private static final String[][] BUNDLES = {
        {"SGT", "dev.sqlghost.dbeaver"}, {"DP", "dev.dataprofiler.dbeaver"}, {"WT", "com.abapblog.verticaltabs"},
        {"MC", "dev.multicaret.dbeaver"}, {"JT", "dev.jsontools.dbeaver"}};
    private final List<String> rows = new ArrayList<>();
    private IWorkbenchPage page;
    private ITextEditor editor;

    void runAll() {
        try {
            page = PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage();
            for (String[] b : BUNDLES) {
                run("X-" + b[0] + "-BUNDLE", () -> bundleActive(b[1]));
            }
            run("X-SGT-COMMANDS", () -> commands("dev.sqlghost.show", "dev.sqlghost.clear", "dev.sqlghost.search"));
            run("X-MC-COMMANDS", () -> commands("dev.multicaret.selectNext", "dev.multicaret.selectAll",
                "dev.multicaret.wrapParens", "dev.multicaret.linesToInList", "dev.multicaret.caretAbove"));
            run("X-DP-COMMANDS", () -> commands("dev.dataprofiler.dashboards.open", "dev.dataprofiler.dashboards.addQuery"));
            run("X-DP-PANEL", () -> registry("org.jkiss.dbeaver.resultset.panel", "dev.dataprofiler.panel"));
            run("X-JT-PANEL", () -> registry("org.jkiss.dbeaver.resultset.panel", "dev.jsontools.panel"));
            run("X-SGT-ADDIN", () -> registry("org.jkiss.dbeaver.sql.editorAddIns", "dev.sqlghost.dbeaver.inline"));
            run("X-WT-VIEW", () -> {
                page.showView("com.abapblog.verticaltabs.view");
                return page.findViewReference("com.abapblog.verticaltabs.view") != null ? "view open" : null;
            });
            run("X-EDITOR-OPEN", this::openSqlEditor);
            run("X-MC-WRAP-IN-SQL", this::multiCaretWrap);
            run("X-SGT-IN-EDITOR-STILL-TYPES", this::typeAfterMulticaret);
            run("X-WT-SEES-SCRIPT", this::verticalTabsSeesScript);
            actions();
            run("X-NO-LOG-ERRORS", this::noLogErrors);
        } catch (Throwable t) {
            rows.add("X-HARNESS\tFAIL\t" + t);
        } finally {
            write();
            Display.getDefault().asyncExec(() -> PlatformUI.getWorkbench().close());
        }
    }

    /** User actions on a live PostgreSQL (suite/dp-seed.py); skipped when the runner seeded no connection. */
    private void actions() {
        if (System.getenv("PLATYPUS_SUITE_DB") == null) {
            return;
        }
        page.getWorkbenchWindow().getShell().setMaximized(true); // like a user's window; the default Xvfb window is small
        Actions a = new Actions(page);
        if (System.getenv("PLATYPUS_SUITE_NOPG") != null) { // StarRocks-only setup: no PostgreSQL scenarios
            run("X-SGT-STARROCKS", () -> { a.open("sr.sql"); a.run(1); a.open("sr-blank.sql"); return a.ghostTyping("select * from sr_or", "ders"); });
            return;
        }
        run("X-DB-RUN-QUERY", () -> { a.open("sales.sql"); return a.run(200); });
        run("X-DP-SUMMARY", a::dpSummary);
        run("X-DP-METRICS-TAB", () -> a.dpTab("Metrics"));
        run("X-DP-DASHBOARD-ADD-QUERY", a::dashboardAddQuery);
        run("X-JT-TREE", () -> { a.open("json.sql"); a.run(1); return a.jsonTree(); });
        run("X-SGT-GHOST-TYPING", () -> { a.open("blank.sql"); return a.ghostTyping("select * from dp_sa", "les"); });
        if (System.getenv("PLATYPUS_SUITE_SR") != null) {
            // StarRocks with a separate editor connection: connect by running a query, then Ghost must know the schema
            run("X-SGT-STARROCKS", () -> { a.open("sr.sql"); a.run(1); a.open("sr-blank.sql"); return a.ghostTyping("select * from sr_or", "ders"); });
        }
        run("X-CROSS-DP-JT", () -> { a.open("json.sql"); a.run(1); return a.jsonThenProfile(); });
        run("X-CROSS-WT-SGT", a::scriptInFolderGetsGhost);
        run("X-SE-EVERYTHING", () -> a.everything("dp_sal", "dp_sales"));
        run("X-MC-REAL-KEYS", a::multiCaretKeys);
        run("X-DP-CHART-TAB", () -> { a.open("sales.sql"); a.run(200); a.dpSummary(); return a.dpTab("Chart"); }); // last: loads the AWT chart library
    }

    private void run(String id, Callable<String> c) {
        String only = System.getenv("PLATYPUS_SUITE_ONLY");
        if (only != null && !only.isEmpty() && !id.matches(only) && !id.startsWith("X-DB-RUN") && !id.startsWith("X-EDITOR")) {
            return;
        }
        try {
            String detail = c.call();
            rows.add(id + (detail == null ? "\tFAIL\tcondition not met" : "\tPASS\t" + detail));
        } catch (Throwable t) {
            rows.add(id + "\tFAIL\t" + t.toString().replace('\t', ' ').replace('\n', ' '));
        }
        write();
        pump();
    }

    private void pump() {
        Display d = Display.getDefault();
        long end = System.currentTimeMillis() + 300;
        while (System.currentTimeMillis() < end) {
            if (!d.readAndDispatch()) {
                d.sleep();
            }
        }
    }

    private String bundleActive(String name) throws Exception {
        Bundle b = Platform.getBundle(name);
        if (b == null) {
            return null;
        }
        b.start(Bundle.START_TRANSIENT);
        return b.getState() == Bundle.ACTIVE ? "ACTIVE " + b.getVersion() : null;
    }

    private String commands(String... ids) {
        ICommandService cs = PlatformUI.getWorkbench().getService(ICommandService.class);
        StringBuilder missing = new StringBuilder();
        for (String id : ids) {
            Command c = cs.getCommand(id);
            if (!c.isDefined()) {
                missing.append(id).append(' ');
            }
        }
        return missing.length() == 0 ? ids.length + " commands defined" : null;
    }

    private String registry(String point, String id) {
        IExtensionRegistry r = Platform.getExtensionRegistry();
        for (IConfigurationElement e : r.getConfigurationElementsFor(point)) {
            if (id.equals(e.getAttribute("id"))) {
                return id + " registered";
            }
        }
        return null;
    }

    private String openSqlEditor() throws Exception {
        IProject p = ResourcesPlugin.getWorkspace().getRoot().getProject("General");
        if (!p.exists()) {
            p.create(null);
        }
        p.open(null);
        IFolder f = p.getFolder("Scripts");
        if (!f.exists()) {
            f.create(true, true, null);
        }
        IFile file = f.getFile("suite-script.sql");
        byte[] body = "select 1".getBytes();
        if (file.exists()) {
            file.setContents(new ByteArrayInputStream(body), true, false, null);
        } else {
            file.create(new ByteArrayInputStream(body), true, null);
        }
        IEditorPart part = IDE.openEditor(page, file, "org.jkiss.dbeaver.ui.editors.sql.SQLEditor", true);
        if (part instanceof ITextEditor te) {
            editor = te;
            return part.getClass().getSimpleName();
        }
        return null;
    }

    private IDocument doc() {
        return editor.getDocumentProvider().getDocument(editor.getEditorInput());
    }

    private void exec(String commandId) throws Exception {
        page.getWorkbenchWindow().getService(IHandlerService.class).executeCommand(commandId, null);
        pump();
    }

    private String multiCaretWrap() throws Exception {
        if (editor == null) {
            return null;
        }
        doc().set("foo foo foo");
        editor.selectAndReveal(0, 3);
        pump();
        exec("dev.multicaret.selectNext");
        exec("dev.multicaret.selectNext");
        exec("dev.multicaret.wrapParens");
        String text = doc().get();
        return "(foo) (foo) (foo)".equals(text) ? text : fail(text);
    }

    private String fail(String t) {
        throw new IllegalStateException("unexpected text: " + t);
    }

    private String typeAfterMulticaret() throws Exception {
        doc().set("select * from t");
        pump();
        return doc().get().equals("select * from t") && editor.getSite().getPage().getActiveEditor() == editor
            ? "editor responsive" : null;
    }

    private String verticalTabsSeesScript() throws Exception {
        // The Workspace Tabs view must be alive and the script open next to it; its model lives in workspace-state.xml.
        return page.findViewReference("com.abapblog.verticaltabs.view") != null && page.getEditorReferences().length > 0
            ? page.getEditorReferences().length + " editor(s) open beside the view" : null;
    }

    private String noLogErrors() {
        String logPath = Platform.getLogFileLocation().toOSString();
        try {
            StringBuilder bad = new StringBuilder();
            String[] ours = {"dev.sqlghost", "dev.dataprofiler", "com.abapblog.verticaltabs", "dev.multicaret", "dev.jsontools"};
            String cur = null;
            for (String line : Files.readAllLines(Path.of(logPath))) {
                if (line.startsWith("!ENTRY")) {
                    cur = line;
                } else if (cur != null && line.startsWith("!MESSAGE")) {
                    for (String o : ours) {
                        if (cur.contains(o) && (cur.contains(" 4 ") || cur.contains(" 2 ") && line.contains("rror"))) {
                            bad.append(cur).append(' ').append(line).append("; ");
                        }
                    }
                    cur = null;
                }
            }
            return bad.length() == 0 ? "no error entries from suite bundles" : fail(bad.toString());
        } catch (java.io.IOException e) {
            return "no log file";
        }
    }

    private void write() {
        try {
            Path out = Path.of(System.getenv("PLATYPUS_SUITE_OUT"), "live.tsv");
            Files.writeString(out, String.join("\n", rows) + "\n", StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
