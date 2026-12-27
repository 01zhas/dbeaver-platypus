package dev.olzhas.dblite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * "Performance profile": a small list of DBeaver result-set preferences that cost time or memory.
 * Pure logic over a key/value view of DBeaver's preference node, so it is testable without DBeaver.
 * Measured on DBeaver CE 26.3.1: the grid freezes the UI ~0.26 ms per loaded row (20 columns), 100k rows = 26 s.
 */
public final class Profile {
    public static final String MAX_ROWS = "resultset.maxrows";
    public static final String ROW_COUNT = "resultset.automatic.row.count";
    public static final String AUTO_FETCH = "resultset.autofetch.next.segment";
    public static final String BIG_FILE = "SQLEditor.script.bigFileLengthBoundary"; // bytes; larger scripts skip full-document syntax parsing
    public static final int MAX_ROWS_CAP = 2000;
    public static final long BIG_FILE_CAP = 512_000;

    public record Change(String key, String label, String current, String proposed) {}

    /** What the profile would change; empty if everything is already at or better than the profile. */
    public static List<Change> plan(Function<String, String> read) {
        List<Change> out = new ArrayList<>();
        String rows = read.apply(MAX_ROWS);
        if (rows != null && parse(rows) > MAX_ROWS_CAP) {
            out.add(new Change(MAX_ROWS, "Rows in the first batch (not a limit)", rows, Integer.toString(MAX_ROWS_CAP)));
        }
        String count = read.apply(ROW_COUNT); // DBeaver default: false
        if ("true".equals(count)) {
            out.add(new Change(ROW_COUNT, "Count rows automatically (extra COUNT query)", count, "false"));
        }
        String fetch = read.apply(AUTO_FETCH); // DBeaver default: true; every fetched segment re-measures all loaded rows
        if (fetch == null || "true".equals(fetch)) {
            out.add(new Change(AUTO_FETCH, "Fetch next rows automatically", fetch == null ? "true (default)" : fetch, "false"));
        }
        String big = read.apply(BIG_FILE); // measured: 1.36 MB / 20k-line script first open 5.2 s -> 2.2 s with 100 KB
        if (big == null || parseLong(big) > BIG_FILE_CAP) {
            out.add(new Change(BIG_FILE, "Skip full syntax parsing for scripts over (bytes)", big == null ? "default" : big, Long.toString(BIG_FILE_CAP)));
        }
        return out;
    }

    /** Applies the changes and returns the previous raw values (null = key was unset) so they can be restored exactly. */
    public static Map<String, String> apply(List<Change> changes, Function<String, String> read, java.util.function.BiConsumer<String, String> write) {
        Map<String, String> before = new LinkedHashMap<>();
        for (Change c : changes) {
            before.put(c.key(), read.apply(c.key()));
            write.accept(c.key(), c.proposed());
        }
        return before;
    }

    private static int parse(String s) { try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; } }
    private static long parseLong(String s) { try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return 0; } }
    private Profile() {}
}
