package dev.platypus;

/** The plug-ins of the suite: what the welcome window and the preferences page show. */
final class Suite {
    /** bundle id, name, tagline, keys, accent RGB, preference page to open (or null), switchable by "enabled" */
    record Item(String bundle, String name, String tagline, String keys, int rgb, String page, boolean switchable) { }

    static final Item[] ITEMS = {
        new Item("dev.sqlghost.dbeaver", "SQL Ghost Text", "Grey inline completion learned from your history and your schema: tables, columns, joins, values.",
            "Tab accept  ·  → one token  ·  Esc dismiss", 0x7C6CF0, "dev.sqlghost.preferences", false),
        new Item("dev.dataprofiler.dbeaver", "Data Profiler", "Profile any result set in a click: counts, nulls, ranges, distributions and charts.",
            "Result panel  ›  Data Profiler  ›  Run", 0x2FB67C, null, false),
        new Item("com.abapblog.verticaltabs", "Workspace Tabs", "Every open script in one searchable list: group, pin, filter, new script with a chosen connection.",
            "Window  ›  Show View  ›  Workspace Tabs", 0xF29D38, null, false),
        new Item("dev.multicaret.dbeaver", "Multi-Caret", "Edit many places at once: next and all occurrences, carets above and below, wrap, lines to IN list.",
            "Alt+J  ·  Ctrl+Alt+Shift+J  ·  Ctrl+Alt+L", 0xE5527A, null, true),
        new Item("dev.jsontools.dbeaver", "JSON Tools", "JSON cells as a tree. Search by key or value, copy the path, the SQL expression or a ready WHERE.",
            "Result panel  ›  JSON Tree", 0x34A8E0, null, true),
        new Item("org.jkiss.dbeaver.data.office", "Office Support", "DBeaver's own Excel (XLSX) export and import, included in the suite.",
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
