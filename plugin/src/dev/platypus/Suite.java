package dev.platypus;

/** The plug-ins of the suite: what the welcome window and the preferences page show. */
final class Suite {
    /** bundle id, name, tagline, keys, accent RGB, preference page to open (or null), switchable by "enabled" */
    record Item(String bundle, String name, String tagline, String keys, int rgb, String page, boolean switchable) { }

    private static final Item[] ALL = {
        new Item("dev.sqlghost.dbeaver", "SQL Ghost Text", "Finishes your SQL as grey text. Tab accepts.",
            "Tab accept  ·  → one token  ·  Esc dismiss", 0, "dev.sqlghost.preferences", false),
        new Item("dev.multicaret.dbeaver", "Multi-Caret", "Edit many places at once. Alt+J: next match.",
            "Alt+J  ·  Ctrl+Alt+Shift+J  ·  Ctrl+Alt+L", 0, null, true),
        new Item("dev.dataprofiler.dbeaver", "Data Profiler", "Nulls, ranges, histograms for any result.",
            "Result panel  ›  Data Profiler  ›  Run", 0, null, false),
        new Item("dev.jsontools.dbeaver", "JSON Tools", "Open a JSON cell as a tree. Copy its path.",
            "Result panel  ›  JSON Tree", 0, null, true),
        new Item("com.abapblog.verticaltabs", "Workspace Tabs", "All open scripts in one searchable list.",
            "Window  ›  Show View  ›  Workspace Tabs", 0, null, false),
        new Item("dev.olzhas.dblite", "DBeaver Lite", "Keeps DBeaver smooth on big results and long scripts.",
            "Preferences  ›  DBeaver Lite  ›  Apply profile", 0, "dev.olzhas.dblite.profile", false),
    };

    /** Rows with a demo in the welcome timeline: the first DEMOS items of ALL, always listed (a missing one reads "Not installed"). */
    static final int DEMOS = 5;

    /** The five demo rows, then the optional plug-ins that have no demo, listed only where installed (all of them in the preview). */
    static final Item[] ITEMS = rows();

    private static Item[] rows() {
        boolean osgi = false;
        try {
            osgi = org.eclipse.core.runtime.Platform.isRunning();
        } catch (Throwable e) {
            // no OSGi: preview
        }
        final boolean running = osgi;
        return java.util.stream.IntStream.range(0, ALL.length)
            .filter(i -> i < DEMOS || !running || org.eclipse.core.runtime.Platform.getBundle(ALL[i].bundle()) != null)
            .mapToObj(i -> ALL[i]).toArray(Item[]::new);
    }


    static final String[] NEWS = {
        "Platypus brings the whole suite in one install, with one place for settings: Preferences > Platypus.",
        "Multi-Caret: Alt+J next occurrence, Ctrl+Alt+Shift+J all, carets above and below, wrap in brackets, lines to IN list.",
        "JSON Tools: JSON Tree panel with search, Copy path, Copy SQL and Copy WHERE for SQLite, PostgreSQL, MySQL, Snowflake.",
        "Workspace Tabs: New script with a chosen connection, Report issue, fixes for state save and undo.",
        "SQL Ghost Text and Data Profiler: Report issue with anonymised diagnostics, number-key and histogram fixes.",
        "Every plug-in keeps its own settings; Multi-Caret and JSON Tools can be switched off here without uninstalling.",
    };

    private Suite() { }
}
