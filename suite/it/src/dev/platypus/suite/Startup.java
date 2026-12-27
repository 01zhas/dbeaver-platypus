package dev.platypus.suite;

import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IStartup;

/** Runs the live cross-plugin scenarios when PLATYPUS_SUITE_OUT is set. Test-only bundle, never shipped. */
public class Startup implements IStartup {
    @Override
    public void earlyStartup() {
        if (System.getenv("PLATYPUS_SUITE_OUT") == null) {
            return;
        }
        Display d = Display.getDefault();
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(Long.getLong("platypus.suite.delay", 15000)); // DBeaver finishes opening its window
            } catch (InterruptedException e) {
                return;
            }
            d.asyncExec(() -> new Scenarios().runAll());
        }, "platypus-suite");
        t.setDaemon(true);
        t.start();
    }
}
