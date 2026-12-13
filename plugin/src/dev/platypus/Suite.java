package dev.platypus;

/** The plug-ins of the suite: what the welcome window and the preferences page show. */
final class Suite {
    /** bundle id, name, tagline, keys, accent RGB, preference page to open (or null), switchable by "enabled" */
    record Item(String bundle, String name, String tagline, String keys, int rgb, String page, boolean switchable) { }

    static final Item[] ITEMS = {
        new Item("dev.sqlghost.dbeaver", "SQL Ghost Text", "Suggests the rest of your SQL as grey text, learned from your own queries and your schema.",
            "Tab accept  ·  → one token  ·  Esc dismiss", 0x7C6CF0, "dev.sqlghost.preferences", false),
        new Item("dev.dataprofiler.dbeaver", "Data Profiler", "Counts, nulls, ranges and charts for any result set.",
            "Result panel  ›  Data Profiler  ›  Run", 0x2FB67C, null, false),
        new Item("com.abapblog.verticaltabs", "Workspace Tabs", "All open scripts in one list you can search, group and pin.",
            "Window  ›  Show View  ›  Workspace Tabs", 0xF29D38, null, false),
        new Item("dev.multicaret.dbeaver", "Multi-Caret", "Edit several places at once: next occurrence, carets above and below, wrap, list to IN (...).",
            "Alt+J  ·  Ctrl+Alt+Shift+J  ·  Ctrl+Alt+L", 0xE5527A, null, true),
        new Item("dev.jsontools.dbeaver", "JSON Tools", "Browse a JSON cell as a tree. Search, and copy the path or a WHERE clause.",
            "Result panel  ›  JSON Tree", 0x34A8E0, null, true),
        new Item("org.jkiss.dbeaver.data.office", "Office Support", "DBeaver's own Excel export and import.",
            "Export data  ›  XLSX", 0x8A94A6, null, false),
    };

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
