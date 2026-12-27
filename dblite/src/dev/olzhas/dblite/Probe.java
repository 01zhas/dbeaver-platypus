package dev.olzhas.dblite;

import java.io.FileWriter;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.swt.widgets.Display;

/**
 * Diagnostics for UI freezes. Writes ONLY: time, freeze length, Java stack frames of the UI thread (class.method:line),
 * heap use, GC time. No SQL, no table/connection names, no paths, no user names, no environment values.
 * Enabled by -Ddblite.probe=<file> or by the preference page checkbox (file in the temp folder).
 */
final class Probe {
    static final long THRESHOLD_MS = 300;
    static final int MAX_FRAMES = 30;

    private final Display display;
    private final String file;
    private volatile long beat = System.nanoTime();
    private final List<GarbageCollectorMXBean> gcs = ManagementFactory.getGarbageCollectorMXBeans();

    static void start(Display display, String file) {
        Probe p = new Probe(display, file);
        p.header();
        p.startHeartbeat();
        p.startWatchdog();
    }

    private Probe(Display display, String file) { this.display = display; this.file = file; }

    private void startHeartbeat() {
        Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            beat = System.nanoTime();
            if (!display.isDisposed()) display.timerExec(50, tick[0]);
        };
        display.asyncExec(() -> display.timerExec(50, tick[0]));
    }

    private void startWatchdog() {
        Thread ui = display.getThread();
        Thread t = new Thread(() -> {
            long lastHeapLine = 0;
            while (!display.isDisposed()) {
                sleep(50);
                long ageMs = (System.nanoTime() - beat) / 1_000_000;
                if (ageMs > THRESHOLD_MS) recordStall(ui);
                if (System.currentTimeMillis() - lastHeapLine > 30_000) {
                    lastHeapLine = System.currentTimeMillis();
                    write("heap " + heapLine());
                }
            }
        }, "DBeaver Lite diagnostics");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        t.start();
    }

    private void recordStall(Thread ui) {
        long startBeat = beat;
        long gcBefore = gcTimeMs();
        Map<String, Integer> stacks = new LinkedHashMap<>();
        String heapAtStart = heapLine();
        int samples = 0;
        while ((System.nanoTime() - beat) / 1_000_000 > THRESHOLD_MS - 100 && samples < 8 && !display.isDisposed()) {
            StackTraceElement[] st = ui.getStackTrace();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(st.length, MAX_FRAMES); i++) sb.append("    at ").append(st[i].getClassName()).append('.').append(st[i].getMethodName())
                .append(':').append(st[i].getLineNumber()).append('\n');
            stacks.merge(sb.toString(), 1, Integer::sum);
            samples++;
            sleep(250);
        }
        // wait until the UI thread is alive again to learn the real length
        while (beat == startBeat && !display.isDisposed() && (System.nanoTime() - startBeat) / 1_000_000 < 120_000) sleep(20);
        long ms = (beat - startBeat) / 1_000_000;
        StringBuilder out = new StringBuilder();
        out.append("STALL ").append(ms).append(" ms, GC time during it ").append(gcTimeMs() - gcBefore).append(" ms, heap at start ").append(heapAtStart).append('\n');
        stacks.forEach((s, n) -> out.append("  stack seen ").append(n).append("x:\n").append(s));
        write(out.toString().stripTrailing());
    }

    private String heapLine() {
        Runtime rt = Runtime.getRuntime();
        return ((rt.totalMemory() - rt.freeMemory()) >> 20) + " MB used of " + (rt.maxMemory() >> 20) + " MB max";
    }

    private long gcTimeMs() {
        long sum = 0;
        for (GarbageCollectorMXBean b : gcs) sum += Math.max(0, b.getCollectionTime());
        return sum;
    }

    private void header() {
        StringBuilder gcNames = new StringBuilder();
        for (GarbageCollectorMXBean b : gcs) gcNames.append(b.getName()).append("; ");
        write("DBeaver Lite diagnostics. Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name")
            + ", cpus " + Runtime.getRuntime().availableProcessors() + ", GC " + gcNames + "heap " + heapLine()
            + "\nContains only freeze times, Java stack frames, heap and GC numbers. Freezes shorter than " + THRESHOLD_MS + " ms are not recorded.");
    }

    private synchronized void write(String line) {
        try (FileWriter w = new FileWriter(file, true)) {
            w.write(java.time.LocalTime.now().withNano(0) + " " + line + "\n");
        } catch (IOException ignored) { }
    }

    private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
