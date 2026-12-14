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
import org.eclipse.swt.graphics.Image;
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
 * The Platypus welcome window. Left: the plug-ins as a plain list. Right: a scripted SQL editor that demonstrates them
 * one by one, in list order: ghost text is accepted, four carets rename an alias, the profiler fills in, a JSON path is
 * copied, the tab rail filters and pins, a result is exported to Excel. The tour plays once; clicking a plug-in plays
 * only its demo and holds the last frame (its settings are one more click, on the selected row). Colours come from the
 * platform theme (light and dark), the code uses the user's editor font. Skippable (button, Esc, click), and with motion
 * off (Preferences > Platypus, or the system's reduce-motion setting) only the last frame is drawn.
 */
final class WelcomeDialog {
    private static Shell open;

    // timeline (seconds)
    private static final double INTRO = 0.3, BEAT = 2.4, END = INTRO + 6 * BEAT;   // six beats, one per plug-in, in list order
    private static final String[] TABS = {"Grid", "Data Profiler", "JSON Tree"};
    private static final int[] BARS = {3, 8, 16, 26, 34, 31, 24, 17, 11, 7, 5, 3, 2, 1};
    private static final int PANEL_Y = 28;
    private static final int LEFT = 28, LCOL = 285, ROW = 58, ROWS_Y = 128;

    private final Shell shell;
    private final Canvas canvas;
    private final Button skip, newsButton;
    private final Font title, bold, body, small, mono;
    private final Map<Integer, Color> colors = new HashMap<>();
    private final boolean dark;
    private final int bg, fg;
    private boolean animate;
    private boolean finished, news;
    private long startNs, lastNs;
    private double freeze = -1;
    private int hover = -1, lastBeat = -2;
    private int selected = -1;                // -1: the whole tour; otherwise the plug-in whose demo is shown
    private double segFrom, segTo;
    private int settingsX = -1;
    private long paintNs, paints;
    private Image leftImg, chromeImg, codeImg, gridImg;
    private String leftKey = "", chromeKey = "", codeKey = "";
    private int lhCache, codeFx, codeFy;
    private boolean codeHas;
    private final java.util.List<int[]> aliasCarets = new java.util.ArrayList<>();
    private int[] typeCaret;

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
        shell.addListener(SWT.Dispose, e -> {
            title.dispose();
            bold.dispose();
            body.dispose();
            small.dispose();
            mono.dispose();
            for (Image im : new Image[] {leftImg, chromeImg, codeImg, gridImg}) {
                if (im != null) {
                    im.dispose();
                }
            }
            colors.values().forEach(Color::dispose);
        });
        shell.setLayout(new GridLayout(1, false));
        canvas = new Canvas(shell, SWT.DOUBLE_BUFFERED | SWT.NO_BACKGROUND);
        GridData g = new GridData(SWT.FILL, SWT.FILL, true, true);
        g.widthHint = 900;
        g.heightHint = 470;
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
            canvas.setFocus();
            if (Boolean.getBoolean("platypus.debug")) {
                System.out.println("platypus click x=" + e.x + " y=" + e.y + " row=" + h + " selected=" + selected + " settingsX=" + settingsX);
            }
            if (h >= 0 && h == selected && settingsX >= 0 && e.x >= settingsX && e.y < ROWS_Y + h * ROW + 18) {
                openSettings(h);
            } else if (h >= 0) {
                play(h);   // show what this plug-in does; settings are one click further, on the selected row
            } else if (!finished && e.x > stageX()) {
                finish();
            }
        });
        canvas.addListener(SWT.KeyDown, e -> {
            if (e.keyCode == SWT.ARROW_DOWN || e.keyCode == SWT.ARROW_UP) {
                int n = Suite.ITEMS.length, cur = selected < 0 ? (e.keyCode == SWT.ARROW_DOWN ? -1 : 0) : selected;
                play((cur + (e.keyCode == SWT.ARROW_DOWN ? 1 : n - 1)) % n);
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
                play(selected);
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
        shell.setMinimumSize(840, 520);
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
                play(-1);
            }
        });
    }

    // ---- playback ----

    private static double segStart(int i) {
        return INTRO + i * BEAT;
    }

    private void openSettings(int i) {
        PreferencesUtil.createPreferenceDialogOn(shell, Suite.ITEMS[i].page() != null ? Suite.ITEMS[i].page() : "dev.platypus.preferences", null, null).open();
    }

    /** Plays the whole tour (sel = -1) or only the demo of plug-in number sel, then holds its last frame. */
    private void play(int sel) {
        selected = sel;
        segFrom = sel < 0 ? 0 : segStart(sel);
        segTo = sel < 0 ? END : segStart(sel + 1);
        animate = !Motion.off() && freeze < 0;
        finished = !animate;
        skip.setText(animate ? "Skip" : "Replay");
        skip.getParent().layout();
        startNs = lastNs = System.nanoTime();
        lastBeat = -2;
        canvas.redraw();
        if (animate) {
            frame();
        }
    }

    /** Time shown when nothing is running: the end of the selected demo, or the end of the tour. */
    private double holdTime() {
        return (selected < 0 ? END : segTo) - 0.001;
    }

    private void finish() {
        finished = true;
        skip.setText("Replay");
        skip.getParent().layout();
        canvas.redraw();
        if (Boolean.getBoolean("platypus.debug")) {
            long n = Math.max(1, paints);
            System.out.println("platypus welcome: cache=" + CACHE + " paints=" + paints + " avg_us=" + (paintNs / n / 1000) + " max_us=" + (maxNs / 1000)
                + " over16ms=" + slow + " text_ops/frame=" + (textOps / n) + " extent_calls/frame=" + (extMiss / n));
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
        double t = segFrom + (System.nanoTime() - startNs) / 1e9;
        if (t >= segTo) {
            finish();
            return;
        }
        Rectangle a = canvas.getClientArea();
        canvas.redraw(stageX() - 20, 0, a.width, a.height, false);
        int b = activeRow(t);
        if (b != lastBeat) {
            lastBeat = b;
            canvas.redraw(LEFT - 14, ROWS_Y - 8, LCOL + 22, ROW * Suite.ITEMS.length + 16, false);
        }
        // a slow machine gets fewer frames (time-based animation stays in step); a very slow one jumps to the final frame
        if (paints > 15 && paintEma > 30e6) {
            finish();
            return;
        }
        d.timerExec(paintEma > 14e6 ? 55 : 33, this::frame);
    }

    private static int beat(double t) {
        return t < INTRO || t >= END ? -1 : (int) ((t - INTRO) / BEAT);
    }

    /** The list row that is marked: the selected plug-in, or the one the tour is on. */
    private int activeRow(double t) {
        return selected >= 0 ? selected : (finished ? -1 : beat(t));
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


    // ---- text helpers: every string goes through here so the work per frame can be counted and cached ----

    private static final boolean CACHE = !Boolean.getBoolean("platypus.nocache");
    private final Map<String, Integer> extents = new HashMap<>();
    private long textOps, extMiss, maxNs, slow;
    private double paintEma;   // smoothed paint time in ns, drives the frame rate
    private static final long SLOW_PAINT = Long.getLong("platypus.slowpaint", 0);   // test hook: fake slow machine, ms

    private void text(GC gc, String s, int x, int y) {
        textOps++;
        gc.drawText(s, x, y, true);
    }

    private int tw(GC gc, String s) {
        if (!CACHE) {
            extMiss++;
            return gc.textExtent(s).x;
        }
        String k = System.identityHashCode(gc.getFont()) + ":" + s;
        Integer v = extents.get(k);
        if (v == null) {
            extMiss++;
            v = gc.textExtent(s).x;
            extents.put(k, v);
        }
        return v;
    }

    // ---- painting ----

    private void paint(GC gc) {
        long t0 = System.nanoTime();
        Rectangle a = canvas.getClientArea();
        double t = freeze >= 0 ? freeze : (finished || !animate ? holdTime() : Math.min(segTo, segFrom + (t0 - startNs) / 1e9));
        gc.setAntialias(SWT.ON);
        gc.setTextAntialias(SWT.ON);
        gc.setBackground(col(bg));
        gc.fillRectangle(a);
        int muted = mix(fg, bg, 0.62), line = mix(fg, bg, 0.16);
        int accent = dark ? 0xD6A06A : 0x8A5A2E;

        paintLeft(gc, t, muted, a);
        int px = stageX(), py = PANEL_Y, pw = a.width - 28 - px, ph = a.height - 24 - py;
        if (pw < 300 || ph < 240) {
            return;
        }
        drawStage(gc, t, px, py, pw, ph, muted, line, accent);
        long ns = System.nanoTime() - t0;
        if (SLOW_PAINT > 0) {
            try {
                Thread.sleep(SLOW_PAINT);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            ns = System.nanoTime() - t0;
        }
        paintNs += ns;
        paintEma = paints < 3 ? ns : paintEma * 0.85 + ns * 0.15;
        maxNs = Math.max(maxNs, ns);
        if (ns > 16_600_000L) {
            slow++;
        }
        paints++;
    }

    /** The left column only changes when the beat, the hovered row or the news toggle changes: draw it once into an image. */
    private void paintLeft(GC gc, double t, int muted, Rectangle a) {
        if (!CACHE) {
            drawLeft(gc, t, muted);
            return;
        }
        String key = activeRow(t) + "|" + selected + "|" + hover + "|" + news + "|" + a.height;
        if (leftImg == null || !key.equals(leftKey)) {
            if (leftImg != null) {
                leftImg.dispose();
            }
            leftKey = key;
            leftImg = new Image(gc.getDevice(), (g, iw, ih) -> {
                g.setAntialias(SWT.ON);
                g.setTextAntialias(SWT.ON);
                g.setBackground(col(bg));
                g.fillRectangle(0, 0, iw, ih);
                drawLeft(g, t, muted);
            }, stageX(), a.height);
        }
        gc.drawImage(leftImg, 0, 0);
    }

    private void drawLeft(GC gc, double t, int muted) {
        int accent = dark ? 0xD6A06A : 0x8A5A2E;
        gc.setFont(title);
        gc.setForeground(col(fg));
        text(gc, "Platypus", LEFT, 28);
        gc.setFont(body);
        gc.setForeground(col(muted));
        int y = 66;
        for (String s : new String[] {"Complete, edit, inspect.", "Without leaving the editor."}) {
            text(gc, s, LEFT, y);
            y += gc.getFontMetrics().getHeight() + 1;
        }
        int active = activeRow(t);
        if (news) {
            y = ROWS_Y;
            for (String s : Suite.NEWS) {
                gc.setForeground(col(fg));
                for (String l : wrap(gc, s, LCOL)) {
                    text(gc, l, LEFT, y);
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
            text(gc, it.name(), LEFT, ry);
            if (on) {
                gc.setFont(small);
                gc.setForeground(col(accent));
                String lbl = "Settings";
                settingsX = LEFT + LCOL - tw(gc, lbl) - 4;
                text(gc, lbl, settingsX, ry + 3);
            }
            gc.setFont(small);
            gc.setForeground(col(on ? fg : muted));
            String desc = ins ? it.tagline() : "Not installed. " + it.tagline();
            int yy = ry + 21;
            for (String l : wrap(gc, desc, LCOL)) {
                if (yy > ry + 21 + 14) {
                    break;
                }
                text(gc, l, LEFT, yy);
                yy += 14;
            }
        }
    }

    private java.util.List<String> wrap(GC gc, String text, int width) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : text.split(" ")) {
            String next = cur.length() == 0 ? w : cur + " " + w;
            if (cur.length() > 0 && tw(gc, next) > width) {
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

    private static final int RW = 112;   // width of the tab rail

    private int panelFill() {
        return dark ? mix(0, bg, 0.22) : mix(0xFFFFFF, bg, 0.7);
    }

    private int lineHeight(GC gc) {
        if (lhCache == 0) {
            Font f = gc.getFont();
            gc.setFont(mono);
            lhCache = gc.getFontMetrics().getHeight() + 5;
            gc.setFont(f);
        }
        return lhCache;
    }

    /** Wraps a drawing routine in an image that SWT re-renders per display scale (crisp on Retina), or draws directly. */
    private Image image(GC gc, int w, int h, org.eclipse.swt.graphics.ImageGcDrawer d) {
        return new Image(gc.getDevice(), d, w, h);
    }

    /** Everything on the panel that never moves: fill, border, tab rail. */
    private void drawChrome(GC gc, int px, int py, int pw, int ph, int lh, int muted, int accent) {
        gc.setAntialias(SWT.ON);
        gc.setTextAntialias(SWT.ON);
        gc.setBackground(col(panelFill()));
        gc.fillRectangle(px, py, pw + 1, ph + 1);
        gc.setForeground(col(mix(fg, bg, 0.28)));
        gc.drawRectangle(px, py, pw, ph);
        gc.setBackground(col(mix(fg, bg, dark ? 0.08 : 0.06)));
        gc.fillRectangle(px + 1, py + 2, RW, ph - 2);
        gc.setFont(small);
        String[][] rail = {{"Revenue", ""}, {"orders.sql", "a"}, {"refunds.sql", ""}, {"Scratch", ""}, {"events.sql", ""}, {"api_dump.sql", ""}};
        int yy = py + 12;
        for (String[] r : rail) {
            boolean head = r[0].equals("Revenue") || r[0].equals("Scratch");
            if (r[1].equals("a")) {
                gc.setBackground(col(mix(accent, bg, 0.18)));
                gc.fillRectangle(px + 1, yy - 3, RW, 20);
                gc.setBackground(col(accent));
                gc.fillRectangle(px + 1, yy - 3, 2, 20);
            }
            gc.setForeground(col(head ? muted : (r[1].equals("a") ? fg : mix(fg, bg, 0.75))));
            text(gc, r[0], px + (head ? 12 : 22), yy);
            yy += 22;
        }
    }

    private void drawStage(GC gc, double t, int px, int py, int pw, int ph, int muted, int line, int accent) {
        int lh = lineHeight(gc);
        if (CACHE) {
            String k = pw + "x" + ph + "x" + lh;
            if (chromeImg == null || !k.equals(chromeKey)) {
                if (chromeImg != null) {
                    chromeImg.dispose();
                }
                chromeKey = k;
                chromeImg = image(gc, pw + 1, ph + 1, (g, iw, ih) -> drawChrome(g, 0, 0, pw, ph, lh, muted, accent));
            }
            gc.drawImage(chromeImg, px, py);
        } else {
            drawChrome(gc, px, py, pw, ph, lh, muted, accent);
        }

        // editor text: depends only on a handful of discrete states, so it is drawn into an image per state
        int ex = px + RW + 22, ey = py + 14;
        double t1 = INTRO, t2 = INTRO + BEAT, t3 = INTRO + 2 * BEAT, t4 = INTRO + 3 * BEAT, t5 = INTRO + 4 * BEAT, t6 = INTRO + 5 * BEAT;
        boolean started = t >= t1, after1 = t >= t1 + 1.9, ghost = t >= t1 + 0.95 && !after1;
        int typed = t < t1 + 0.1 ? 0 : (int) Math.min(4, (t - t1 - 0.1) / 0.16);
        if (t >= t1 + 0.95) {
            typed = 4;
        }
        int sel = t < t2 + 0.2 ? 0 : (int) Math.min(4, (t - t2 - 0.2) / 0.35 + 1);
        int ord = t < t2 + 1.8 ? 0 : (int) Math.min(3, (t - t2 - 1.8) / 0.2 + 1);
        boolean selecting = ord == 0;
        int cy = ey + 5 * lh + 8;
        int bx = px + RW + 1, by = py + 2, bw = pw - RW - 2, bh = cy - by + 1;
        String ck = started + "," + typed + "," + ghost + "," + after1 + "," + (selecting ? sel : 0) + "," + ord + "," + bw + "," + bh;
        final int ftyped = typed, fsel = selecting ? sel : 0, ford = ord;
        final boolean fghost = ghost, fstarted = started;
        if (!CACHE) {
            aliasCarets.clear();
            typeCaret = null;
            codeHas = false;
            drawCode(gc, ex, ey, bx, bw, lh, fstarted, ftyped, fghost, fsel, ford, accent);
        } else {
            if (codeImg == null || !ck.equals(codeKey)) {
                if (codeImg != null) {
                    codeImg.dispose();
                }
                codeKey = ck;
                aliasCarets.clear();
                typeCaret = null;
                codeHas = false;
                codeImg = image(gc, bw, bh, (g, iw, ih) -> {
                    aliasCarets.clear();
                    typeCaret = null;
                    codeHas = false;
                    drawCode(g, ex - bx, ey - by, 0, iw, lh, fstarted, ftyped, fghost, fsel, ford, accent);
                });
            }
            gc.drawImage(codeImg, bx, by);
        }
        boolean caretOn = (t * 1.6) % 1.0 < 0.6;
        int cox = CACHE ? bx : 0, coy = CACHE ? by : 0;
        if (caretOn) {
            gc.setForeground(col(fg));
            if (!selecting && t < t3) {
                for (int[] c : aliasCarets) {
                    gc.drawLine(cox + c[0], coy + c[1], cox + c[0], coy + c[1] + lh - 3);
                }
            }
            if (typeCaret != null && typed < 4) {
                gc.drawLine(cox + typeCaret[0], coy + typeCaret[1], cox + typeCaret[0], coy + typeCaret[1] + lh - 3);
            }
        }
        if (t >= t5 && t < t6) {
            drawRailSearch(gc, t - t5, px, py, ph, muted, accent);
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
                text(gc, cnt, kx - tw(gc, cnt), ey + 3);
            }
        }

        // result strip
        int tabY = cy + 8;
        gc.setFont(small);
        int[] tx = new int[3], tws = new int[3];
        int x = ex;
        for (int i = 0; i < 3; i++) {
            tws[i] = tw(gc, TABS[i]);
            tx[i] = x;
            x += tws[i] + 22;
        }
        double pos = t < t3 + 0.1 ? 0 : (t < t4 + 0.1 ? inOut((t - t3 - 0.1) / 0.35) : 1 + inOut((t - t4 - 0.1) / 0.35));
        int near = (int) Math.round(pos);
        for (int i = 0; i < 3; i++) {
            gc.setForeground(col(i == near ? fg : muted));
            text(gc, TABS[i], tx[i], tabY);
        }
        int i0 = (int) Math.floor(pos), i1 = Math.min(2, i0 + 1);
        double f = pos - i0;
        int ux = (int) (tx[i0] + (tx[i1] - tx[i0]) * f), uw = (int) (tws[i0] + (tws[i1] - tws[i0]) * f);
        gc.setBackground(col(accent));
        gc.fillRectangle(ux, tabY + 18, uw, 2);
        int ry = tabY + 30;
        if (t < t3 + 0.1) {
            if (CACHE) {
                if (gridImg == null) {
                    gridImg = image(gc, 300, 5 * 19 + 2, (g, iw, ih) -> {
                        g.setAntialias(SWT.ON);
                        g.setTextAntialias(SWT.ON);
                        g.setBackground(col(panelFill()));
                        g.fillRectangle(0, 0, iw, ih);
                        drawGrid(g, 0, 0, muted);
                    });
                }
                gc.drawImage(gridImg, ex, ry);
            } else {
                drawGrid(gc, ex, ry, muted);
            }
        } else if (t < t4 + 0.1) {
            drawProfile(gc, t - t3, ex, ry, muted, accent);
        } else {
            drawTree(gc, t - t4, ex, ry, px + pw, muted, accent);
            if (t >= t6) {
                drawExport(gc, t - t6, ex, ry + 158, Math.min(320, px + pw - ex - 24), muted, accent);
            }
        }
    }

    /** Workspace Tabs: the rail filters as you type, then the match is pinned. */
    private void drawRailSearch(GC gc, double tau, int px, int py, int ph, int muted, int accent) {
        gc.setBackground(col(mix(fg, bg, dark ? 0.08 : 0.06)));
        gc.fillRectangle(px + 1, py + 1, RW, ph - 1);
        gc.setFont(small);
        int bx = px + 8, by = py + 8, bw = RW - 16;
        gc.setBackground(col(panelFill()));
        gc.fillRoundRectangle(bx, by, bw, 22, 5, 5);
        gc.setForeground(col(mix(fg, bg, 0.35)));
        gc.drawRoundRectangle(bx, by, bw - 1, 21, 5, 5);
        int typed = tau < 0.5 ? 0 : (int) Math.min(3, (tau - 0.5) / 0.3 + 1);
        gc.setForeground(col(typed == 0 ? muted : fg));
        text(gc, typed == 0 ? "Search scripts" : "ord".substring(0, typed), bx + 7, by + 4);
        double dim = clamp((tau - 0.5) / 0.8);
        boolean filtered = tau >= 1.3, pinned = tau >= 1.7;
        int y = py + 42;
        if (pinned) {
            gc.setForeground(col(muted));
            text(gc, "Pinned", px + 12, y);
            y += 22;
        } else if (!filtered) {
            gc.setForeground(col(muted));
            text(gc, "Revenue", px + 12, y);
            y += 22;
        }
        String[] names = {"orders.sql", "refunds.sql", "events.sql", "api_dump.sql"};
        for (int i = 0; i < names.length; i++) {
            if (filtered && i > 0) {
                break;
            }
            if (i == 0) {
                gc.setBackground(col(mix(accent, bg, 0.18)));
                gc.fillRectangle(px + 1, y - 3, RW, 20);
                gc.setBackground(col(accent));
                gc.fillRectangle(px + 1, y - 3, 2, 20);
                gc.setForeground(col(fg));
            } else {
                gc.setAlpha((int) (255 - 175 * dim));
                gc.setForeground(col(mix(fg, bg, 0.75)));
            }
            text(gc, names[i], px + 22, y);
            gc.setAlpha(255);
            if (i == 0 && pinned) {
                gc.setBackground(col(accent));
                gc.fillOval(px + RW - 18, y, 7, 7);
                gc.setForeground(col(accent));
                gc.drawLine(px + RW - 15, y + 7, px + RW - 15, y + 12);
            }
            y += 22;
        }
    }

    /** Office Support: the XLSX export, as a small card with a progress bar. */
    private void drawExport(GC gc, double tau, int x, int y, int w, int muted, int accent) {
        double p = out((tau - 0.5) / 1.1);
        gc.setAlpha((int) (255 * out(tau / 0.25)));
        gc.setBackground(col(panelFill()));
        gc.fillRoundRectangle(x, y, w, 92, 8, 8);
        gc.setForeground(col(mix(fg, bg, 0.3)));
        gc.drawRoundRectangle(x, y, w - 1, 91, 8, 8);
        gc.setFont(small);
        gc.setForeground(col(fg));
        text(gc, "Export data  \u203a  XLSX", x + 14, y + 12);
        gc.setForeground(col(muted));
        text(gc, "revenue.xlsx", x + 14, y + 32);
        gc.setBackground(col(mix(fg, bg, 0.12)));
        gc.fillRoundRectangle(x + 14, y + 56, w - 28, 8, 4, 4);
        gc.setBackground(col(accent));
        gc.fillRoundRectangle(x + 14, y + 56, Math.max(8, (int) ((w - 28) * p)), 8, 4, 4);
        if (tau > 1.7) {
            gc.setForeground(col(fg));
            text(gc, "Saved: 18,204 rows", x + 14, y + 70);
        }
        gc.setAlpha(255);
    }

    /**
     * The five editor lines, selection boxes and the divider. Coordinates: (ex, ey) is the text origin, x0 the left edge of the surface. Carets are recorded, not drawn, so blinking costs nothing.
     */
    private void drawCode(GC gc, int ex, int ey, int x0, int w, int lh, boolean started, int typed, boolean ghost,
        int sel, int ord, int accent) {
        gc.setAntialias(SWT.ON);
        gc.setTextAntialias(SWT.ON);
        if (CACHE) {
            gc.setBackground(col(panelFill()));
            gc.fillRectangle(0, 0, w, ey + 5 * lh + 9);
        }
        gc.setFont(mono);
        String alias = ord == 0 ? "o" : "ord".substring(0, ord);
        boolean selecting = ord == 0;
        Seg[][] lines = {
            {new Seg("SELECT", 1), new Seg(" c.name,", 0)},
            !started ? new Seg[] {} : (typed < 4 ? new Seg[] {new Seg("       " + "SUM(".substring(0, typed), 0)}
                : new Seg[] {new Seg("       SUM(", 0), new Seg(alias, ghost ? 2 : 3), new Seg(".total) AS revenue", ghost ? 2 : 0)}),
            {new Seg("FROM", 1), new Seg(" customers c", 0)},
            {new Seg("JOIN", 1), new Seg(" orders ", 0), new Seg(alias, 3), new Seg(" ON ", 0), new Seg(alias, 3), new Seg(".customer_id = c.id", 0)},
            {new Seg("WHERE", 1), new Seg(" ", 0), new Seg(alias, 3), new Seg(".status = 'paid'", 0)},
        };
        int aliasIdx = 0;
        for (int i = 0; i < lines.length; i++) {
            int ly = ey + i * lh;
            gc.setForeground(col(mix(fg, bg, 0.5)));
            text(gc, Integer.toString(i + 1), ex - 8 - tw(gc, "0"), ly);
            int x = ex + 14;
            for (Seg s : lines[i]) {
                int sw = s.text().isEmpty() ? 0 : tw(gc, s.text());
                if (s.kind() == 3) {
                    int idx = aliasIdx++;
                    if (selecting && idx < sel) {
                        gc.setBackground(col(mix(accent, bg, 0.4)));
                        gc.fillRectangle(x, ly - 1, Math.max(sw, 7), lh - 2);
                        if (idx == sel - 1) {
                            codeFx = x + 4;
                            codeFy = ly + lh / 2;
                            codeHas = true;
                        }
                    }
                    if (!selecting) {
                        aliasCarets.add(new int[] {x + sw + 1, ly});
                    }
                }
                if (s.kind() == 2) {
                    codeFx = x + sw;
                    codeFy = ly + lh / 2;
                    codeHas = true;
                }
                gc.setForeground(col(s.kind() == 1 ? accent : s.kind() == 2 ? mix(fg, bg, 0.38) : fg));
                if (!s.text().isEmpty()) {
                    text(gc, s.text(), x, ly);
                }
                x += sw;
            }
            if (i == 1 && started && typed < 4) {
                typeCaret = new int[] {x + 1, ly};
                codeFx = x;
                codeFy = ly + lh / 2;
                codeHas = true;
            }
        }
        gc.setForeground(col(mix(fg, bg, 0.16)));
        int dy = ey + 5 * lh + 8;
        gc.drawLine(x0, dy, x0 + w, dy);
    }

    private int keycap(GC gc, String s, int right, int y) {
        int w = tw(gc, s) + 14;
        gc.setBackground(col(mix(fg, bg, 0.08)));
        gc.fillRoundRectangle(right - w, y, w, 22, 5, 5);
        gc.setForeground(col(mix(fg, bg, 0.35)));
        gc.drawRoundRectangle(right - w, y, w - 1, 21, 5, 5);
        gc.setForeground(col(fg));
        text(gc, s, right - w + 7, y + 4);
        return right - w - 10;
    }

    private void drawGrid(GC gc, int x, int y, int muted) {
        gc.setFont(small);
        String[][] rows = {{"name", "revenue"}, {"Aster Freight", "18,420.50"}, {"Birch & Co", "12,806.00"}, {"Calder Foods", "9,114.25"}, {"Dunmore Labs", "7,650.00"}};
        for (int i = 0; i < rows.length; i++) {
            gc.setForeground(col(i == 0 ? muted : fg));
            text(gc, rows[i][0], x, y + i * 19);
            text(gc, rows[i][1], x + 250 - tw(gc, rows[i][1]), y + i * 19);
        }
    }

    private void drawProfile(GC gc, double t, int x, int y, int muted, int accent) {
        gc.setFont(small);
        int rows = (int) (18204 * out(t / 1.0));
        gc.setForeground(col(fg));
        text(gc, "revenue", x, y - 2);
        gc.setForeground(col(muted));
        text(gc, "number  ·  " + String.format("%,d", rows) + " rows", x + 62, y - 2);
        int base = y + 112;
        for (int i = 0; i < BARS.length; i++) {
            double p = out((t - 0.2 - i * 0.06) / 0.45);
            int h = (int) (BARS[i] * 2.4 * p);
            gc.setBackground(col(accent));
            gc.fillRectangle(x + i * 19, base - h, 14, h);
        }
        gc.setForeground(col(mix(fg, bg, 0.3)));
        gc.drawLine(x - 4, base, x + BARS.length * 19, base);
        if (t > 1.4) {
            gc.setForeground(col(fg));
            text(gc, "min 4.20    median 61.50    max 1,204.00    null 0.8%", x, base + 8);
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
            gc.setAlpha((int) (255 * p));
            String val = rows[i][2].toString();
            if (i == 0 || val.startsWith("[") || val.startsWith("{")) {
                boolean open = (Boolean) rows[i][3];
                gc.setBackground(col(muted));
                int cyy = ry + lh / 2 - 1;
                gc.fillPolygon(open ? new int[] {rx, cyy - 2, rx + 7, cyy - 2, rx + 3, cyy + 3} : new int[] {rx + 1, cyy - 4, rx + 1, cyy + 4, rx + 6, cyy});
            }
            gc.setForeground(col(fg));
            text(gc, (String) rows[i][1], rx + 12, ry);
            gc.setForeground(col(muted));
            text(gc, val, rx + 12 + tw(gc, (String) rows[i][1]) + 10, ry);
            gc.setAlpha(255);
        }
        if (t > 1.9) {
            gc.setFont(small);
            String done = t > 2.3 ? "Copied" : "Copy path";
            String chip = "$.items[0].sku";
            int cw = tw(gc, chip) + tw(gc, "Copy path") + 40;
            int cx = Math.min(x + 110, maxRight - cw - 12), cy = y + 5 * lh - 2;
            gc.setAlpha((int) (255 * out((t - 1.9) / 0.25)));
            gc.setBackground(col(mix(fg, bg, 0.1)));
            gc.fillRoundRectangle(cx, cy, cw, 24, 6, 6);
            gc.setForeground(col(mix(fg, bg, 0.35)));
            gc.drawRoundRectangle(cx, cy, cw - 1, 23, 6, 6);
            gc.setForeground(col(fg));
            text(gc, chip, cx + 10, cy + 5);
            gc.setForeground(col(accent));
            text(gc, done, cx + 22 + tw(gc, chip), cy + 5);
            gc.setAlpha(255);
        }
    }
}
