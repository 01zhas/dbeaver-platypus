package dev.olzhas.dblite;

import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IStartup;

/** Collects garbage while the UI is idle so heap pressure (and DBeaver's false "file too large" warning) does not build up. */
public class LiteStartup implements IStartup {
    private volatile long lastInput = System.currentTimeMillis();
    private volatile long lastGc = 0;
    private volatile long lastAfter = -1;

    @Override
    public void earlyStartup() {
        Display display = Display.getDefault();
        String probeFile = System.getProperty("dblite.probe");
        if (probeFile == null && org.eclipse.core.runtime.preferences.InstanceScope.INSTANCE.getNode("dev.olzhas.dblite").getBoolean("diag", false)) {
            probeFile = new java.io.File(System.getProperty("java.io.tmpdir"), "dblite-diagnostics.txt").getPath();
        }
        if (probeFile != null) Probe.start(display, probeFile);
        display.asyncExec(() -> {
            Runnable touch = () -> lastInput = System.currentTimeMillis();
            for (int type : new int[] {SWT.KeyDown, SWT.MouseDown, SWT.MouseWheel}) {
                display.addFilter(type, e -> touch.run());
            }
        });
        if (Boolean.getBoolean("dblite.nogc")) return;
        Job job = new Job("DBeaver Lite heap watchdog") {
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                try {
                    Runtime rt = Runtime.getRuntime();
                    long now = System.currentTimeMillis();
                    if (HeapPolicy.shouldCollect(rt.maxMemory(), rt.totalMemory(), rt.freeMemory(), now - lastInput, now - lastGc, lastAfter)) {
                        long before = rt.totalMemory() - rt.freeMemory();
                        System.gc();
                        lastGc = System.currentTimeMillis();
                        long after = rt.totalMemory() - rt.freeMemory();
                        lastAfter = after;
                        Platform.getLog(LiteStartup.class).info("DBeaver Lite: idle GC " + (before >> 20) + " MB -> " + (after >> 20) + " MB");
                    }
                } finally {
                    schedule(5000);
                }
                return Status.OK_STATUS;
            }
        };
        job.setSystem(true);
        job.setPriority(Job.DECORATE);
        job.schedule(10000);
    }
}
