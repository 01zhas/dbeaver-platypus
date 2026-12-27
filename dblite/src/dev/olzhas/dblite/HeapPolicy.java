package dev.olzhas.dblite;

/** Pure decision logic, unit-testable without DBeaver. */
public final class HeapPolicy {
    /** Same formula DBeaver's SQLScriptMemoryEstimate uses to decide a file is "too large". */
    public static long dbeaverReserve(long max) { return Math.max(256L << 20, max / 4); }

    /** Heap occupancy (including uncollected garbage) above which we collect while idle. Below DBeaver's own warning level. */
    public static long threshold(long max) { return Math.max(0, max - dbeaverReserve(max) - Math.max(128L << 20, max / 16)); }

    /**
     * lastAfterUsed: heap in use right after our previous GC, or -1. A full GC on a heap full of live objects costs
     * about a second (measured: 20M small objects, 4 GB heap, 1.2 s), so never repeat it unless 256 MB of new data arrived since.
     */
    public static boolean shouldCollect(long max, long total, long free, long idleMs, long sinceLastGcMs, long lastAfterUsed) {
        long used = total - free;
        if (idleMs < 3000 || sinceLastGcMs < 30000 || used <= threshold(max)) return false;
        return lastAfterUsed < 0 || used - lastAfterUsed >= (256L << 20);
    }
    private HeapPolicy() {}
}
