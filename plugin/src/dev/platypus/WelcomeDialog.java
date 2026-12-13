package dev.platypus;

import org.eclipse.core.runtime.Platform;
import org.eclipse.swt.SWT;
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
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.dialogs.PreferencesUtil;
import org.osgi.framework.Bundle;

/**
 * The Platypus welcome window: one animated canvas (cards fade and slide in one after another, the card under the cursor
 * lifts, the Multi-Caret card shows carets blinking). Colours come from the platform theme, so light and dark both work;
 * with animations off (Preferences > Platypus) it paints the final state at once.
 */
final class WelcomeDialog {
    private static Shell open;
    private static final int COLS = 2, CARD_H = 104, GAP = 14, PAD = 28, HEAD = 92;

    private final Shell shell;
    private final Canvas canvas;
    private final boolean animate;
    private final Font title, name, body, small;
    private final long start = System.currentTimeMillis();
    private boolean news;
    private int hover = -1;
    private final float[] lift = new float[Suite.ITEMS.length];
    private boolean running;

    static void show(Shell parent) {
        if (open != null && !open.isDisposed()) {
            open.forceActive();
            return;
        }
        open = new WelcomeDialog(parent).shell;
    }

    private WelcomeDialog(Shell parent) {
        animate = Prefs.get(Prefs.ANIMATE, true) && System.getProperty("platypus.noanim") == null;
        shell = new Shell(parent, SWT.SHELL_TRIM & ~SWT.MAX);
        shell.setText("Welcome to Platypus");
        shell.setLayout(new GridLayout(1, false));
        Display d = shell.getDisplay();
        title = font(d, 26, SWT.BOLD);
        name = font(d, 13, SWT.BOLD);
        body = font(d, 10, SWT.NORMAL);
        small = font(d, 9, SWT.NORMAL);
        shell.addListener(SWT.Dispose, e -> { title.dispose(); name.dispose(); body.dispose(); small.dispose(); });
        canvas = new Canvas(shell, SWT.DOUBLE_BUFFERED | SWT.NO_BACKGROUND);
        int rows = (Suite.ITEMS.length + COLS - 1) / COLS;
        GridData g = new GridData(SWT.FILL, SWT.FILL, true, true);
        g.widthHint = 2 * PAD + COLS * 360 + (COLS - 1) * GAP;
        g.heightHint = HEAD + rows * (CARD_H + GAP) + 8;
        canvas.setLayoutData(g);
        canvas.addListener(SWT.Paint, e -> paint(e.gc));
        canvas.addListener(SWT.MouseMove, e -> { int h = news ? -1 : cardAt(e.x, e.y); if (h != hover) { hover = h; canvas.setCursor(h < 0 ? null : d.getSystemCursor(SWT.CURSOR_HAND)); tick(); } });
        canvas.addListener(SWT.MouseExit, e -> { hover = -1; tick(); });
        canvas.addListener(SWT.MouseUp, e -> { int h = news ? -1 : cardAt(e.x, e.y); if (h >= 0) { activate(h); } });
        org.eclipse.swt.widgets.Composite row = new org.eclipse.swt.widgets.Composite(shell, SWT.NONE);
        row.setLayout(new GridLayout(5, false));
        row.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Button bar = new Button(row, SWT.CHECK);
        bar.setText("Show this window at startup");
        bar.setSelection(Prefs.get(Prefs.WELCOME, true));
        bar.addListener(SWT.Selection, e -> Prefs.put(Prefs.WELCOME, bar.getSelection()));
        Button toggle = new Button(row, SWT.PUSH);
        toggle.setText("What's new");
        toggle.addListener(SWT.Selection, e -> { news = !news; toggle.setText(news ? "The suite" : "What's new"); canvas.redraw(); });
        Button prefs = new Button(row, SWT.PUSH);
        prefs.setText("Platypus settings…");
        prefs.addListener(SWT.Selection, e -> PreferencesUtil.createPreferenceDialogOn(shell, "dev.platypus.preferences", null, null).open());
        Button close = new Button(row, SWT.PUSH);
        close.setText("Close");
        close.addListener(SWT.Selection, e -> shell.close());
        // one row of controls under the canvas
        bar.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, true, false));
        shell.setLayout(new GridLayout(1, false));
        shell.pack();
        Rectangle pb = parent.getBounds(), sb = shell.getBounds();
        shell.setLocation(pb.x + (pb.width - sb.width) / 2, pb.y + (pb.height - sb.height) / 3);
        shell.open();
        tick();
    }

    private static Font font(Display d, int pt, int style) {
        FontData[] fd = d.getSystemFont().getFontData();
        for (FontData f : fd) {
            f.setHeight(pt);
            f.setStyle(style);
        }
        return new Font(d, fd);
    }

    private void activate(int i) {
        Suite.Item it = Suite.ITEMS[i];
        PreferencesUtil.createPreferenceDialogOn(shell, it.page() != null ? it.page() : "dev.platypus.preferences", null, null).open();
    }

    private Rectangle card(int i, int w) {
        int cw = (w - 2 * PAD - (COLS - 1) * GAP) / COLS;
        return new Rectangle(PAD + (i % COLS) * (cw + GAP), HEAD + (i / COLS) * (CARD_H + GAP), cw, CARD_H);
    }

    private int cardAt(int x, int y) {
        int w = canvas.getClientArea().width;
        for (int i = 0; i < Suite.ITEMS.length; i++) {
            if (card(i, w).contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (float) Math.pow(1 - t, 3);
    }

    private float appear(int i) {
        if (!animate) {
            return 1;
        }
        return ease((System.currentTimeMillis() - start - 250L - i * 130L) / 520f);
    }

    /** Runs a frame loop while something moves (intro, hover lift, blinking carets), then stops. */
    private void tick() {
        if (running || shell.isDisposed()) {
            return;
        }
        running = true;
        Display d = shell.getDisplay();
        Runnable r = new Runnable() {
            @Override
            public void run() {
                if (shell.isDisposed()) {
                    return;
                }
                boolean moving = false;
                for (int i = 0; i < lift.length; i++) {
                    float target = animate ? (i == hover ? 1 : 0) : 0;
                    float v = lift[i] + (target - lift[i]) * 0.28f;
                    if (Math.abs(v - target) < 0.01f) {
                        v = target;
                    } else {
                        moving = true;
                    }
                    lift[i] = v;
                }
                boolean intro = animate && System.currentTimeMillis() - start < 250L + lift.length * 130L + 560L;
                canvas.redraw();
                if (animate && (moving || intro || !news)) {
                    d.timerExec(moving || intro ? 16 : 120, this); // idle: only the carets blink
                } else {
                    running = false;
                }
            }
        };
        d.timerExec(0, r);
    }

    private static Color mix(Display d, RGB a, RGB b, float t) {
        return new Color(d, (int) (a.red + (b.red - a.red) * t), (int) (a.green + (b.green - a.green) * t), (int) (a.blue + (b.blue - a.blue) * t));
    }

    private void paint(GC gc) {
        Display d = shell.getDisplay();
        Rectangle area = canvas.getClientArea();
        RGB bg = shell.getBackground().getRGB(); // the themed shell colours (dark theme), not the GTK system colours
        RGB fg = shell.getForeground().getRGB();
        boolean dark = (bg.red * 299 + bg.green * 587 + bg.blue * 114) / 1000 < 128;
        Color cBg = new Color(d, bg), cFg = new Color(d, fg), cDim = mix(d, fg, bg, 0.35f), cCard = mix(d, bg, fg, dark ? 0.10f : 0.045f);
        Color cEdge = mix(d, bg, fg, dark ? 0.22f : 0.14f);
        gc.setAntialias(SWT.ON);
        gc.setTextAntialias(SWT.ON);
        gc.setBackground(cBg);
        gc.fillRectangle(area);
        float head = animate ? ease((System.currentTimeMillis() - start) / 500f) : 1;
        gc.setAlpha((int) (255 * head));
        gc.setFont(title);
        gc.setForeground(cFg);
        gc.drawString("Platypus", PAD, (int) (22 + (1 - head) * 14), true);
        gc.setFont(body);
        gc.setForeground(cDim);
        Bundle self = Platform.getBundle(Prefs.NODE);
        gc.drawString((news ? "What's new" : "Six plug-ins, one install") + (self == null ? "" : "   ·   " + self.getVersion()), PAD + 2, 62, true);
        gc.setAlpha(255);
        if (news) {
            int y = HEAD;
            for (int i = 0; i < Suite.NEWS.length; i++) {
                float p = animate ? ease((System.currentTimeMillis() - start) / 300f) : 1;
                gc.setAlpha((int) (255 * p));
                gc.setForeground(cFg);
                gc.setFont(body);
                gc.setBackground(cFg);
                gc.fillOval(PAD, y + 5, 6, 6);
                gc.setBackground(cBg);
                wrap(gc, Suite.NEWS[i], PAD + 18, y, area.width - 2 * PAD - 18);
                y += 48;
            }
        } else {
            for (int i = 0; i < Suite.ITEMS.length; i++) {
                card(gc, d, i, area.width, cCard, cEdge, cFg, cDim, dark);
            }
        }
        gc.setAlpha(255);
        cBg.dispose(); cFg.dispose(); cDim.dispose(); cCard.dispose(); cEdge.dispose();
    }

    private void card(GC gc, Display d, int i, int width, Color cCard, Color cEdge, Color cFg, Color cDim, boolean dark) {
        float p = appear(i);
        if (p <= 0) {
            return;
        }
        Suite.Item it = Suite.ITEMS[i];
        Rectangle r = card(i, width);
        int dy = (int) ((1 - p) * 26 - lift[i] * 4);
        r.y += dy;
        gc.setAlpha((int) (255 * p));
        Color accent = new Color(d, (it.rgb() >> 16) & 255, (it.rgb() >> 8) & 255, it.rgb() & 255);
        gc.setBackground(cCard);
        gc.fillRoundRectangle(r.x, r.y, r.width, r.height, 14, 14);
        gc.setForeground(lift[i] > 0.05f ? accent : cEdge);
        gc.setLineWidth(lift[i] > 0.05f ? 2 : 1);
        gc.drawRoundRectangle(r.x, r.y, r.width - 1, r.height - 1, 14, 14);
        gc.setBackground(accent);
        gc.fillRoundRectangle(r.x + 12, r.y + 14, 5, 26, 5, 5);
        gc.setFont(name);
        gc.setForeground(cFg);
        gc.drawString(it.name(), r.x + 26, r.y + 12, true);
        Bundle b = Platform.getBundle(it.bundle());
        boolean off = it.switchable() && !Prefs.nodeFor(it.bundle()).getBoolean("enabled", true);
        String state = b == null ? "not installed" : off ? "switched off" : "ready  " + b.getVersion().getMajor() + "." + b.getVersion().getMinor() + "." + b.getVersion().getMicro();
        gc.setFont(small);
        gc.setForeground(b == null || off ? cDim : accent);
        Point sz = gc.textExtent(state);
        gc.drawString(state, r.x + r.width - sz.x - 14, r.y + 15, true);
        gc.setFont(body);
        gc.setForeground(cDim);
        wrap(gc, it.tagline(), r.x + 26, r.y + 40, r.width - 40);
        gc.setFont(small);
        gc.setForeground(accent);
        if ("dev.multicaret.dbeaver".equals(it.bundle())) {
            caretDemo(gc, r, cFg, accent);
        } else {
            gc.drawString(it.keys(), r.x + 26, r.y + r.height - 22, true);
        }
        accent.dispose();
    }

    /** Two carets blinking at the end of repeated words: the idea of Multi-Caret in one line. */
    private void caretDemo(GC gc, Rectangle r, Color fg, Color accent) {
        long t = System.currentTimeMillis() - start;
        String typed = animate ? "user_id".substring(0, (int) Math.min(7, t / 220 % 14 < 7 ? t / 220 % 14 : 14 - t / 220 % 14)) : "user_id";
        gc.setFont(small);
        gc.setForeground(accent);
        String line = "select " + typed + ", " + typed;
        int x = r.x + 26, y = r.y + r.height - 22;
        gc.drawString("select ", x, y, true);
        int w1 = gc.textExtent("select ").x, wt = gc.textExtent(typed).x, wc = gc.textExtent(", ").x;
        gc.drawString(typed, x + w1, y, true);
        gc.drawString(", ", x + w1 + wt, y, true);
        gc.drawString(typed, x + w1 + wt + wc, y, true);
        if (!animate || t / 500 % 2 == 0) {
            gc.setForeground(fg);
            gc.drawLine(x + w1 + wt + 1, y, x + w1 + wt + 1, y + 14);
            gc.drawLine(x + w1 + wt + wc + wt + 1, y, x + w1 + wt + wc + wt + 1, y + 14);
        }
        gc.setForeground(accent);
        gc.drawString("   Alt+J", x + w1 + wt + wc + wt + 6, y, true);
    }

    /** Draws text wrapped to the width, at most two lines. */
    private static void wrap(GC gc, String text, int x, int y, int w) {
        StringBuilder line = new StringBuilder();
        int lines = 0;
        for (String word : text.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (gc.textExtent(next).x > w && line.length() > 0) {
                gc.drawString(line.toString(), x, y + lines * 17, true);
                line = new StringBuilder(word);
                if (++lines == 2) {
                    return;
                }
            } else {
                line = new StringBuilder(next);
            }
        }
        gc.drawString(line.toString(), x, y + lines * 17, true);
    }
}
