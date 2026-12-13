package dev.platypus;

import java.util.HashMap;
import java.util.Map;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.swt.SWT;
import org.eclipse.swt.accessibility.AccessibleAdapter;
import org.eclipse.swt.accessibility.AccessibleEvent;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.dialogs.PreferencesUtil;

/**
 * The Platypus welcome window. Left: the plug-ins as a plain list. Right: one scripted take of a SQL editor, with the
 * mascot resting on its top edge (the water line) and turning its bill toward whatever happens: ghost text is accepted,
 * four carets rename an alias, the profiler fills in, a JSON path is copied. The list marker follows the take. Colours come
 * from the platform theme (light and dark), the code uses the user's editor font. The take is skippable (button, Esc,
 * click), and with motion off (Preferences > Platypus, or the system's reduce-motion setting) only the final frame is drawn.
 */
final class WelcomeDialog {
    private static Shell open;

    // timeline (seconds)
    private static final double INTRO = 0.6, BEAT = 2.4, END = INTRO + 4 * BEAT;
    private static final String[] TABS = {"Grid", "Data Profiler", "JSON Tree"};
    private static final int[] BARS = {3, 8, 16, 26, 34, 31, 24, 17, 11, 7, 5, 3, 2, 1};
    private static final int LEFT = 28, LCOL = 285, ROW = 58, ROWS_Y = 128;

    private final Shell shell;
    private final Canvas canvas;
    private final Button skip, newsButton;
    private final Font title, bold, body, small, mono;
    private final Map<Integer, Color> colors = new HashMap<>();
    private final Mascot mascot;
    private final boolean dark;
    private final int bg, fg;
    private boolean animate;
    private boolean finished, news;
    private long startNs, lastNs;
    private double freeze = -1;
    private int hover = -1, lastBeat = -2;
    private float headAngle = 6, focusX, focusY;
    private boolean hasFocus;
    private long paintNs, paints;

    static void show(Shell parent) {
        if (open != null && !open.isDisposed()) {
            open.forceActive();
            return;
        }
        open = new WelcomeDialog(parent).shell;
    }

    private WelcomeDialog(Shell parent) {
        Motion.probeAsync();
        shell = new Shell(parent, SWT.SHELL_TRIM);
        shell.setText("Welcome to Platypus");
        Display d = shell.getDisplay();
        bg = rgb(shell.getBackground());
        fg = rgb(shell.getForeground());
        dark = luminance(bg) < 0.5;
        title = font(d, 20, SWT.BOLD);
        bold = font(d, 11, SWT.BOLD);
        body = font(d, 10, SWT.NORMAL);
        small = font(d, 9, SWT.NORMAL);
        FontData[] md = JFaceResources.getTextFont().getFontData();
        for (FontData f : md) {
            f.setHeight(10);
        }
        mono = new Font(d, md);
        mascot = new Mascot(d);
        shell.addListener(SWT.Dispose, e -> {
            title.dispose();
            bold.dispose();
            body.dispose();
            small.dispose();
            mono.dispose();
            mascot.dispose();
            colors.values().forEach(Color::dispose);
        });
        shell.setLayout(new GridLayout(1, false));
        canvas = new Canvas(shell, SWT.DOUBLE_BUFFERED | SWT.NO_BACKGROUND);
        GridData g = new GridData(SWT.FILL, SWT.FILL, true, true);
        g.widthHint = 900;
        g.heightHint = 520;
        canvas.setLayoutData(g);
        canvas.addListener(SWT.Paint, e -> paint(e.gc));
        canvas.addListener(SWT.Resize, e -> canvas.redraw());
        canvas.addListener(SWT.MouseMove, e -> {
            int h = rowAt(e.x, e.y);
            if (h != hover) {
                hover = h;
                canvas.setCursor(h < 0 ? null : d.getSystemCursor(SWT.CURSOR_HAND));
                canvas.redraw(LEFT - 8, ROWS_Y - 8, LCOL + 16, ROW * Suite.ITEMS.length + 16, false);
            }
        });
        canvas.addListener(SWT.MouseExit, e -> {
            hover = -1;
            canvas.redraw(LEFT - 8, ROWS_Y - 8, LCOL + 16, ROW * Suite.ITEMS.length + 16, false);
        });
        canvas.addListener(SWT.MouseUp, e -> {
            int h = rowAt(e.x, e.y);
            if (h >= 0) {
                PreferencesUtil.createPreferenceDialogOn(shell, Suite.ITEMS[h].page() != null ? Suite.ITEMS[h].page() : "dev.platypus.preferences", null, null).open();
            } else if (!finished && e.x > stageX()) {
                finish();
            }
        });
        canvas.getAccessible().addAccessibleListener(new AccessibleAdapter() {
            @Override
            public void getName(AccessibleEvent e) {
                StringBuilder sb = new StringBuilder("Platypus: complete, edit, inspect without leaving the editor. ");
                for (Suite.Item it : Suite.ITEMS) {
                    sb.append(it.name()).append(": ").append(it.tagline()).append(' ');
                }
                e.result = sb.toString();
            }
        });
        Composite row = new Composite(shell, SWT.NONE);
        row.setLayout(new GridLayout(5, false));
        row.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Button again = new Button(row, SWT.CHECK);
        again.setText("Show again after Platypus updates");
        again.setSelection(Prefs.get(Prefs.WELCOME, true));
        again.addListener(SWT.Selection, e -> Prefs.put(Prefs.WELCOME, again.getSelection()));
        again.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, true, false));
        newsButton = new Button(row, SWT.PUSH);
        newsButton.setText("What's new");
        newsButton.addListener(SWT.Selection, e -> {
            news = !news;
            newsButton.setText(news ? "The suite" : "What's new");
            canvas.redraw();
        });
        skip = new Button(row, SWT.PUSH);
        skip.setText("Skip");
        Button settings = new Button(row, SWT.PUSH);
        settings.setText("Platypus settings…");
        settings.addListener(SWT.Selection, e -> PreferencesUtil.createPreferenceDialogOn(shell, "dev.platypus.preferences", null, null).open());
        Button close = new Button(row, SWT.PUSH);
        close.setText("Close");
        close.addListener(SWT.Selection, e -> shell.close());
        skip.addListener(SWT.Selection, e -> {
            if (finished) {
                play();
            } else {
                finish();
            }
        });
        shell.setDefaultButton(close);
        shell.addListener(SWT.Traverse, e -> {
            if (e.detail == SWT.TRAVERSE_ESCAPE) {
                e.doit = false;
                if (finished) {
                    shell.close();
                } else {
                    finish();
                }
            }
        });
        shell.setMinimumSize(840, 540);
        shell.pack();
        Rectangle pb = parent.getBounds(), sb = shell.getBounds();
        shell.setLocation(pb.x + (pb.width - sb.width) / 2, pb.y + (pb.height - sb.height) / 3);
        String fz = System.getProperty("platypus.freeze");
        if (fz != null) {
            freeze = Double.parseDouble(fz);
        }
        shell.open();
        // give the motion probe a moment (it runs off the UI thread) before deciding
        d.timerExec(150, () -> {
            if (!shell.isDisposed()) {
                play();
            }
        });
    }

    // ---- playback ----

    private void play() {
        animate = !Motion.off() && freeze < 0;
        finished = !animate;
        skip.setText(animate ? "Skip" : "Replay");
        skip.getParent().layout();
        startNs = lastNs = System.nanoTime();
        headAngle = 6;
        lastBeat = -2;
        canvas.redraw();
        if (animate) {
            frame();
        }
    }

    private void finish() {
        finished = true;
        skip.setText("Replay");
        skip.getParent().layout();
        canvas.redraw();
        if (Boolean.getBoolean("platypus.debug")) {
            System.out.println("platypus welcome: " + paints + " paints, avg " + (paintNs / Math.max(1, paints) / 1000) + " us");
        }
    }

    private void frame() {
        if (shell.isDisposed() || finished) {
            return;
        }
        Display d = shell.getDisplay();
        if (!shell.isVisible() || shell.getMinimized()) {
            d.timerExec(300, this::frame);
            return;
        }
        double t = (System.nanoTime() - startNs) / 1e9;
        if (t >= END) {
            finish();
            return;
        }
        Rectangle a = canvas.getClientArea();
        canvas.redraw(stageX() - 20, 0, a.width, a.height, false);
        int b = beat(t);
        if (b != lastBeat) {
            lastBeat = b;
            canvas.redraw(LEFT - 14, ROWS_Y - 8, LCOL + 22, ROW * Suite.ITEMS.length + 16, false);
        }
        d.timerExec(33, this::frame);
    }

    private static int beat(double t) {
        return t < INTRO || t >= END ? -1 : (int) ((t - INTRO) / BEAT);
    }

    // ---- helpers ----

    private static Font font(Display d, int pt, int style) {
        FontData[] fd = d.getSystemFont().getFontData();
        for (FontData f : fd) {
            f.setHeight(pt);
            f.setStyle(style);
        }
        return new Font(d, fd);
    }

    private static int rgb(Color c) {
        return (c.getRed() << 16) | (c.getGreen() << 8) | c.getBlue();
    }

    private static double luminance(int c) {
        return (0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255)) / 255;
    }

    /** a over b, weight w of a. */
    private static int mix(int a, int b, double w) {
        int r = (int) Math.round(((a >> 16) & 255) * w + ((b >> 16) & 255) * (1 - w));
        int g = (int) Math.round(((a >> 8) & 255) * w + ((b >> 8) & 255) * (1 - w));
        int bl = (int) Math.round((a & 255) * w + (b & 255) * (1 - w));
        return (r << 16) | (g << 8) | bl;
    }

    private Color col(int rgb) {
        return colors.computeIfAbsent(rgb & 0xFFFFFF, v -> new Color(shell.getDisplay(), new RGB(v >> 16, (v >> 8) & 255, v & 255)));
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static double out(double x) {
        return 1 - Math.pow(1 - clamp(x), 3);
    }

    private static double inOut(double x) {
        x = clamp(x);
        return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2;
    }

    private int stageX() {
        return LEFT + LCOL + 34;
    }

    private int rowAt(int x, int y) {
        if (news || x < LEFT || x > LEFT + LCOL || y < ROWS_Y) {
            return -1;
        }
        int i = (y - ROWS_Y) / ROW;
        return i < Suite.ITEMS.length ? i : -1;
    }

    private static boolean installed(Suite.Item it) {
        if (System.getProperty("platypus.preview") != null) {
            return true;
        }
        try {
            return Platform.getBundle(it.bundle()) != null;
        } catch (Throwable e) {
            return true; // no OSGi (stand-alone preview)
        }
    }

    // ---- painting ----

    private void paint(GC gc) {
        long t0 = System.nanoTime();
        Rectangle a = canvas.getClientArea();
        double t = freeze >= 0 ? freeze : (finished || !animate ? END + 1 : Math.min(END, (t0 - startNs) / 1e9));
        double dt = Math.min(0.1, (t0 - lastNs) / 1e9);
        lastNs = t0;
        gc.setAntialias(SWT.ON);
        gc.setTextAntialias(SWT.ON);
        gc.setBackground(col(bg));
        gc.fillRectangle(a);
        int muted = mix(fg, bg, 0.62), line = mix(fg, bg, 0.16);
        int accent = dark ? 0xD6A06A : 0x8A5A2E;

        drawLeft(gc, t, muted);
        int sx = stageX(), px = sx, wy = 126, pw = a.width - 28 - sx, py = wy, ph = a.height - 24 - wy;
        if (pw < 300 || ph < 240) {
            return;
        }

        // mascot, resting on the edge; head follows the focus point
        float ms = (float) Math.max(0.9, Math.min(1.6, (pw - 24) / 330.0));
        float ox = px + 184 * ms + 12 - (float) ((1 - out(t / 0.6)) * 220), oy = wy;
        float pvx = ox + Mascot.PIVOT_X * ms, pvy = oy + Mascot.PIVOT_Y * ms;
        double want = 4;
        if (hasFocus && t >= INTRO + 0.4 && t < END - 0.2) {
            want = 1.3 * (Math.toDegrees(Math.atan2(focusY - pvy, focusX - pvx)) - 8);
            want = Math.max(-4, Math.min(28, want));
        }
        // dip when the suggestion is accepted
        double acc = INTRO + 1.9;
        if (t >= acc && t < acc + 0.4) {
            want += 14 * Math.sin(Math.PI * (t - acc) / 0.4);
        }
        headAngle = freeze >= 0 ? (float) want : headAngle + (float) ((want - headAngle) * (1 - Math.exp(-dt * 9)));
        Mascot.Ink ink = new Mascot.Ink(col(dark ? 0xB98652 : 0x8A5A2E), col(dark ? 0x8F6339 : 0x6B4423), col(dark ? 0xC99A66 : 0xA06F40),
            col(dark ? 0x3A352F : 0x45403B), col(dark ? 0x8E8780 : 0x8A837B), col(dark ? 0x15130F : 0x1D1A18));
        // the mascot goes first: the panel is drawn over it, so a bill that turns down dips into the water
        mascot.draw(gc, shell.getDisplay(), ox, oy, ms, headAngle, ink);
        drawStage(gc, t, px, py, pw, ph, muted, line, accent);
        drawRipples(gc, t, ox, oy, ms);
        paintNs += System.nanoTime() - t0;
        paints++;
    }

    private void drawRipples(GC gc, double t, float ox, float oy, float ms) {
        double[] starts = {INTRO, INTRO + 0.95, INTRO + 1.9, INTRO + BEAT + 0.2, INTRO + 2 * BEAT, INTRO + 3 * BEAT};
        float[] tip = Mascot.billTip(ox, oy, ms, headAngle);
        gc.setForeground(col(dark ? 0xA39D96 : 0x7A736C));
        for (double s : starts) {
            double p = (t - s - 0.15) / 1.0;
            if (p < 0 || p > 1) {
                continue;
            }
            int rx = (int) (6 + 46 * out(p)), ry = (int) (2 + 7 * out(p));
            gc.setAlpha((int) (200 * (1 - p)));
            gc.drawArc((int) tip[0] - rx, (int) oy - ry, 2 * rx, 2 * ry, 0, 180);
        }
        gc.setAlpha(255);
    }

    private void drawLeft(GC gc, double t, int muted) {
        int accent = dark ? 0xD6A06A : 0x8A5A2E;
        gc.setFont(title);
        gc.setForeground(col(fg));
        gc.drawText("Platypus", LEFT, 28, true);
        gc.setFont(body);
        gc.setForeground(col(muted));
        int y = 66;
        for (String s : new String[] {"Complete, edit, inspect.", "Without leaving the editor."}) {
            gc.drawText(s, LEFT, y, true);
            y += gc.getFontMetrics().getHeight() + 1;
        }
        int active = beat(t);
        if (news) {
            y = ROWS_Y;
            for (String s : Suite.NEWS) {
                gc.setForeground(col(fg));
                for (String l : wrap(gc, s, LCOL)) {
                    gc.drawText(l, LEFT, y, true);
                    y += gc.getFontMetrics().getHeight() + 1;
                }
                y += 9;
            }
            return;
        }
        for (int i = 0; i < Suite.ITEMS.length; i++) {
            Suite.Item it = Suite.ITEMS[i];
            int ry = ROWS_Y + i * ROW;
            boolean on = i == active, ins = installed(it);
            if (i == hover) {
                gc.setBackground(col(mix(fg, bg, 0.06)));
                gc.fillRoundRectangle(LEFT - 8, ry - 5, LCOL + 16, ROW - 6, 6, 6);
            }
            if (on) {
                gc.setBackground(col(accent));
                gc.fillRectangle(LEFT - 14, ry - 1, 3, 38);
            }
            gc.setFont(bold);
            gc.setForeground(col(ins ? (active >= 0 && !on ? mix(fg, bg, 0.62) : fg) : muted));
            gc.drawText(it.name(), LEFT, ry, true);
            gc.setFont(small);
            gc.setForeground(col(on ? fg : muted));
            String desc = ins ? it.tagline() : "Not installed. " + it.tagline();
            int yy = ry + 21;
            for (String l : wrap(gc, desc, LCOL)) {
                if (yy > ry + 21 + 14) {
                    break;
                }
                gc.drawText(l, LEFT, yy, true);
                yy += 14;
            }
        }
    }

    private java.util.List<String> wrap(GC gc, String text, int width) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : text.split(" ")) {
            String next = cur.length() == 0 ? w : cur + " " + w;
            if (cur.length() > 0 && gc.textExtent(next).x > width) {
                out.add(cur.toString());
                cur = new StringBuilder(w);
            } else {
                cur = new StringBuilder(next);
            }
        }
        if (cur.length() > 0) {
            out.add(cur.toString());
        }
        return out;
    }

    // ---- the stage: panel, rail, editor, result strip ----

    private record Seg(String text, int kind) { }   // kind: 0 text, 1 keyword, 2 ghost, 3 alias

    private void drawStage(GC gc, double t, int px, int py, int pw, int ph, int muted, int line, int accent) {
        hasFocus = false;
        double water = out((t - 0.05) / 0.5);
        gc.setBackground(col(dark ? mix(0, bg, 0.22) : mix(0xFFFFFF, bg, 0.7)));
        gc.fillRectangle(px, py, (int) (pw * water), ph);
        if (water < 1) {
            gc.setForeground(col(line));
            gc.drawLine(px, py, px + (int) (pw * water), py);
            return;
        }
        gc.setForeground(col(mix(fg, bg, 0.28)));
        gc.drawRectangle(px, py, pw, ph);
        // water: a translucent band under the edge and a brighter 2 px line
        for (int i = 0; i < 14; i++) {
            gc.setAlpha(46 - i * 3);
            gc.setBackground(col(fg));
            gc.fillRectangle(px + 1, py + 2 + i, pw - 1, 1);
        }
        gc.setAlpha(255);
        gc.setForeground(col(mix(fg, bg, 0.45)));
        gc.drawLine(px, py, px + pw, py);
        gc.drawLine(px, py + 1, px + pw, py + 1);
        // rail
        int rw = 112;
        gc.setBackground(col(mix(fg, bg, dark ? 0.08 : 0.06)));
        gc.fillRectangle(px + 1, py + 2, rw, ph - 2);
        gc.setFont(small);
        String[][] rail = {{"Revenue", ""}, {"orders.sql", "a"}, {"refunds.sql", ""}, {"Scratch", ""}, {"events.sql", ""}, {"api_dump.sql", ""}};
        int yy = py + 12;
        for (String[] r : rail) {
            boolean head = r[0].equals("Revenue") || r[0].equals("Scratch");
            if (r[1].equals("a")) {
                gc.setBackground(col(mix(accent, bg, 0.18)));
                gc.fillRectangle(px + 1, yy - 3, rw, 20);
                gc.setBackground(col(accent));
                gc.fillRectangle(px + 1, yy - 3, 2, 20);
            }
            gc.setForeground(col(head ? muted : (r[1].equals("a") ? fg : mix(fg, bg, 0.75))));
            gc.drawText(r[0], px + (head ? 12 : 22), yy, true);
            yy += 22;
        }

        // editor
        gc.setFont(mono);
        int lh = gc.getFontMetrics().getHeight() + 5;
        int ex = px + rw + 14, ey = py + 14;
        int b = beat(t);
        double t1 = INTRO, t2 = INTRO + BEAT, t3 = INTRO + 2 * BEAT, t4 = INTRO + 3 * BEAT;
        boolean after1 = t >= t1 + 1.9, ghost = t >= t1 + 0.95 && !after1;
        int typed = t < t1 + 0.1 ? 0 : (int) Math.min(4, (t - t1 - 0.1) / 0.16);
        if (t >= t1 + 0.95) {
            typed = 4;
        }
        int sel = t < t2 + 0.2 ? 0 : (int) Math.min(4, (t - t2 - 0.2) / 0.35 + 1);
        int ord = t < t2 + 1.8 ? 0 : (int) Math.min(3, (t - t2 - 1.8) / 0.2 + 1);
        String alias = ord == 0 ? "o" : "ord".substring(0, ord);
        boolean selecting = ord == 0;
        Seg[][] lines = {
            {new Seg("SELECT", 1), new Seg(" c.name,", 0)},
            t < t1 ? new Seg[] {} : (typed < 4 ? new Seg[] {new Seg("       " + "SUM(".substring(0, typed), 0)}
                : new Seg[] {new Seg("       SUM(", 0), new Seg(alias, ghost ? 2 : 3), new Seg(".total) AS revenue", ghost ? 2 : 0)}),
            {new Seg("FROM", 1), new Seg(" customers c", 0)},
            {new Seg("JOIN", 1), new Seg(" orders ", 0), new Seg(alias, 3), new Seg(" ON ", 0), new Seg(alias, 3), new Seg(".customer_id = c.id", 0)},
            {new Seg("WHERE", 1), new Seg(" ", 0), new Seg(alias, 3), new Seg(".status = 'paid'", 0)},
        };
        int aliasIdx = 0;
        boolean caretOn = (t * 1.6) % 1.0 < 0.6;
        for (int i = 0; i < lines.length; i++) {
            int ly = ey + i * lh;
            gc.setForeground(col(mix(fg, bg, 0.5)));
            gc.drawText(Integer.toString(i + 1), ex - 8 - gc.textExtent("0").x, ly, true);
            int x = ex + 14;
            for (Seg s : lines[i]) {
                int w = s.text().isEmpty() ? 0 : gc.textExtent(s.text()).x;
                if (s.kind() == 3) {
                    int idx = aliasIdx++;
                    if (selecting && idx < sel) {
                        gc.setBackground(col(mix(accent, bg, 0.4)));
                        gc.fillRectangle(x, ly - 1, Math.max(w, 7), lh - 2);
                        if (idx == sel - 1) {
                            focusX = x + 4;
                            focusY = ly + lh / 2;
                            hasFocus = true;
                        }
                    }
                    if (!selecting && t < t3 && caretOn) {
                        gc.setForeground(col(fg));
                        gc.drawLine(x + w + 1, ly, x + w + 1, ly + lh - 3);
                    }
                }
                if (s.kind() == 2) {
                    focusX = x + w;
                    focusY = ly + lh / 2;
                    hasFocus = true;
                }
                gc.setForeground(col(s.kind() == 1 ? accent : s.kind() == 2 ? mix(fg, bg, 0.38) : fg));
                gc.drawText(s.text(), x, ly, true);
                x += w;
            }
            if (i == 1 && t >= t1 && typed < 4 && caretOn) {
                gc.setForeground(col(fg));
                gc.drawLine(x + 1, ly, x + 1, ly + lh - 3);
                focusX = x;
                focusY = ly + lh / 2;
                hasFocus = true;
            }
        }
        // key cues (top right of the editor)
        gc.setFont(small);
        int kx = px + pw - 16;
        if (t >= t1 + 1.75 && t < t1 + 2.5) {
            keycap(gc, "Tab", kx, ey);
        }
        if (t >= t2 + 0.15 && t < t2 + 2.3) {
            kx = keycap(gc, "Alt+J", kx, ey);
            if (sel >= 2) {
                String cnt = Math.min(sel, 4) + " selected";
                gc.setForeground(col(muted));
                gc.drawText(cnt, kx - gc.textExtent(cnt).x, ey + 3, true);
            }
        }

        // result strip
        int cy = ey + 5 * lh + 8;
        gc.setForeground(col(line));
        gc.drawLine(px + rw + 1, cy, px + pw - 1, cy);
        int tabY = cy + 8;
        gc.setFont(small);
        int[] tx = new int[3], tw = new int[3];
        int x = ex;
        for (int i = 0; i < 3; i++) {
            tw[i] = gc.textExtent(TABS[i]).x;
            tx[i] = x;
            x += tw[i] + 22;
        }
        double pos = t < t3 + 0.1 ? 0 : (t < t4 + 0.1 ? inOut((t - t3 - 0.1) / 0.35) : 1 + inOut((t - t4 - 0.1) / 0.35));
        int near = (int) Math.round(pos);
        for (int i = 0; i < 3; i++) {
            gc.setForeground(col(i == near ? fg : muted));
            gc.drawText(TABS[i], tx[i], tabY, true);
        }
        int i0 = (int) Math.floor(pos), i1 = Math.min(2, i0 + 1);
        double f = pos - i0;
        int ux = (int) (tx[i0] + (tx[i1] - tx[i0]) * f), uw = (int) (tw[i0] + (tw[i1] - tw[i0]) * f);
        gc.setBackground(col(accent));
        gc.fillRectangle(ux, tabY + 18, uw, 2);
        int ry = tabY + 30;
        if (t < t3 + 0.1) {
            drawGrid(gc, ex, ry, muted);
        } else if (t < t4 + 0.1) {
            drawProfile(gc, t - t3, ex, ry, muted, accent);
        } else {
            drawTree(gc, t - t4, ex, ry, px + pw, muted, accent);
        }
    }

    private int keycap(GC gc, String s, int right, int y) {
        Point e = gc.textExtent(s);
        int w = e.x + 14;
        gc.setBackground(col(mix(fg, bg, 0.08)));
        gc.fillRoundRectangle(right - w, y, w, 22, 5, 5);
        gc.setForeground(col(mix(fg, bg, 0.35)));
        gc.drawRoundRectangle(right - w, y, w - 1, 21, 5, 5);
        gc.setForeground(col(fg));
        gc.drawText(s, right - w + 7, y + 4, true);
        return right - w - 10;
    }

    private void drawGrid(GC gc, int x, int y, int muted) {
        gc.setFont(small);
        String[][] rows = {{"name", "revenue"}, {"Aster Freight", "18,420.50"}, {"Birch & Co", "12,806.00"}, {"Calder Foods", "9,114.25"}, {"Dunmore Labs", "7,650.00"}};
        for (int i = 0; i < rows.length; i++) {
            gc.setForeground(col(i == 0 ? muted : fg));
            gc.drawText(rows[i][0], x, y + i * 19, true);
            Point p = gc.textExtent(rows[i][1]);
            gc.drawText(rows[i][1], x + 250 - p.x, y + i * 19, true);
        }
    }

    private void drawProfile(GC gc, double t, int x, int y, int muted, int accent) {
        gc.setFont(small);
        int rows = (int) (18204 * out(t / 1.0));
        gc.setForeground(col(fg));
        gc.drawText("revenue", x, y - 2, true);
        gc.setForeground(col(muted));
        gc.drawText("number  ·  " + String.format("%,d", rows) + " rows", x + 62, y - 2, true);
        int base = y + 112;
        for (int i = 0; i < BARS.length; i++) {
            double p = out((t - 0.2 - i * 0.06) / 0.45);
            int h = (int) (BARS[i] * 2.4 * p);
            gc.setBackground(col(accent));
            gc.fillRectangle(x + i * 19, base - h, 14, h);
        }
        focusX = x + 4 * 19 + 7;
        focusY = y + 40;
        hasFocus = t > 0.3;
        gc.setForeground(col(mix(fg, bg, 0.3)));
        gc.drawLine(x - 4, base, x + BARS.length * 19, base);
        if (t > 1.4) {
            gc.setForeground(col(fg));
            gc.drawText("min 4.20    median 61.50    max 1,204.00    null 0.8%", x, base + 8, true);
        }
    }

    private void drawTree(GC gc, double t, int x, int y, int maxRight, int muted, int accent) {
        gc.setFont(mono);
        int lh = gc.getFontMetrics().getHeight() + 3;
        Object[][] rows = {
            {0, "$", "", true}, {1, "id", "4021", false}, {1, "items", "[2]", true}, {2, "0", "{2}", true},
            {3, "sku", "\"PX-204\"", false}, {3, "qty", "3", false}, {2, "1", "{2}", false},
        };
        for (int i = 0; i < rows.length; i++) {
            double p = out((t - 0.25 - i * 0.2) / 0.3);
            if (p <= 0) {
                break;
            }
            int ry = y + i * lh;
            int rx = x + (Integer) rows[i][0] * 16;
            boolean isSel = i == 4 && t > 1.7;
            if (isSel) {
                gc.setBackground(col(mix(accent, bg, 0.32)));
                gc.fillRectangle(x - 4, ry - 1, 215, lh);
            }
            if (isSel || i == Math.min(6, (int) ((t - 0.25) / 0.2)) && t < 1.7) {
                focusX = x + 150;
                focusY = ry + lh / 2;
                hasFocus = true;
            }
            gc.setAlpha((int) (255 * p));
            String val = rows[i][2].toString();
            if (i == 0 || val.startsWith("[") || val.startsWith("{")) {
                boolean open = (Boolean) rows[i][3];
                gc.setBackground(col(muted));
                int cyy = ry + lh / 2 - 1;
                gc.fillPolygon(open ? new int[] {rx, cyy - 2, rx + 7, cyy - 2, rx + 3, cyy + 3} : new int[] {rx + 1, cyy - 4, rx + 1, cyy + 4, rx + 6, cyy});
            }
            gc.setForeground(col(fg));
            gc.drawText((String) rows[i][1], rx + 12, ry, true);
            gc.setForeground(col(muted));
            gc.drawText(val, rx + 12 + gc.textExtent((String) rows[i][1]).x + 10, ry, true);
            gc.setAlpha(255);
        }
        if (t > 1.9) {
            gc.setFont(small);
            String done = t > 2.3 ? "Copied" : "Copy path";
            String chip = "$.items[0].sku";
            int cw = gc.textExtent(chip).x + gc.textExtent("Copy path").x + 40;
            int cx = Math.min(x + 110, maxRight - cw - 12), cy = y + 5 * lh - 2;
            gc.setAlpha((int) (255 * out((t - 1.9) / 0.25)));
            gc.setBackground(col(mix(fg, bg, 0.1)));
            gc.fillRoundRectangle(cx, cy, cw, 24, 6, 6);
            gc.setForeground(col(mix(fg, bg, 0.35)));
            gc.drawRoundRectangle(cx, cy, cw - 1, 23, 6, 6);
            gc.setForeground(col(fg));
            gc.drawText(chip, cx + 10, cy + 5, true);
            gc.setForeground(col(accent));
            gc.drawText(done, cx + 22 + gc.textExtent(chip).x, cy + 5, true);
            gc.setAlpha(255);
        }
    }
}
