package dev.platypus;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Device;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Path;
import org.eclipse.swt.graphics.Transform;

/**
 * The Platypus mark, drawn from a few vector paths (absolute M, L, C, Z only). It floats on a waterline at y = 0 and
 * faces right: low flat back, broad beaver tail, a webbed foot on the edge, and a soft spatulate bill that can turn
 * toward whatever the demo is doing. The head and bill are one group that rotates about the neck.
 */
final class Mascot {
    static final float PIVOT_X = 44, PIVOT_Y = -10;
    static final float BILL_TIP_X = 132, BILL_TIP_Y = -20;

    private static final String TAIL = "M -176,2 C -184,-6 -160,-19 -124,-14 C -112,-12 -106,-6 -106,2 Z";
    private static final String BODY = "M -116,2 C -116,-22 -84,-31 -42,-31 C -6,-31 22,-28 40,-21 C 54,-16 58,-7 58,2 Z";
    private static final String HEAD = "M 30,-16 C 30,-36 46,-43 62,-39 C 72,-37 78,-29 78,-18 C 78,-8 72,0 62,2 L 40,2 Z";
    private static final String BILL = "M 66,-34 C 86,-35 112,-30 130,-25 C 137,-23 137,-17 130,-16 C 112,-13 88,-9 66,-9 Z";
    private static final String UNDER = "M 70,-10 C 90,-11 112,-14 130,-17";
    private static final String BELLY = "M -112,2 C -108,-8 -70,-12 -30,-12 C 10,-12 40,-10 58,-4 L 58,2 Z";
    private static final String FOOT = "M 10,1 C 8,-6 20,-9 25,-4 C 28,-11 40,-11 42,-4 C 47,-10 56,-6 53,1 Z";

    private final Path tail, body, head, bill, foot, under, belly;

    Mascot(Device d) {
        tail = path(d, TAIL);
        body = path(d, BODY);
        head = path(d, HEAD);
        bill = path(d, BILL);
        foot = path(d, FOOT);
        under = path(d, UNDER);
        belly = path(d, BELLY);
    }

    void dispose() {
        tail.dispose();
        body.dispose();
        head.dispose();
        bill.dispose();
        foot.dispose();
        under.dispose();
        belly.dispose();
    }

    /** Palette of the mark: fur, shaded fur, bill and its lighter rim, eye. */
    record Ink(Color fur, Color shade, Color belly, Color bill, Color rim, Color eye) { }

    /** Draws it with the waterline origin at (x, y), uniform scale s, head turned by headDeg (clockwise, bill down). */
    void draw(GC gc, Device d, float x, float y, float s, float headDeg, Ink ink) {
        Transform t = new Transform(d);
        try {
            t.translate(x, y);
            t.scale(s, s);
            gc.setTransform(t);
            gc.setAntialias(SWT.ON);
            gc.setBackground(ink.fur());
            gc.fillPath(tail);
            gc.fillPath(body);
            gc.setBackground(ink.belly());
            gc.fillPath(belly);
            gc.setBackground(ink.fur());
            gc.fillPath(foot);
            gc.setForeground(ink.shade());
            gc.setLineWidth(1);
            gc.drawPath(foot);
            gc.drawLine(25, -3, 25, 1);
            gc.drawLine(41, -3, 41, 1);
            // tail hatching and short hair strokes along the back
            for (int i = 0; i < 4; i++) {
                gc.drawLine(-170 + i * 14, -2, -166 + i * 14, -11);
            }
            int[] hx = {-98, -80, -62, -44, -26, -8, 10, 28};
            int[] hy = {-17, -23, -26, -27, -27, -26, -24, -20};
            for (int i = 0; i < hx.length; i++) {
                gc.drawLine(hx[i], hy[i], hx[i] - 5, hy[i] + 6);
            }
            // head group, turned about the neck
            t.translate(PIVOT_X, PIVOT_Y);
            t.rotate(headDeg);
            t.translate(-PIVOT_X, -PIVOT_Y);
            gc.setTransform(t);
            gc.setBackground(ink.fur());
            gc.fillPath(head);
            gc.setBackground(ink.bill());
            gc.fillPath(bill);
            gc.setForeground(ink.rim());
            gc.setLineWidth(2);
            gc.drawPath(bill);
            gc.setForeground(ink.rim());
            gc.setLineWidth(2);
            gc.drawPath(under);
            gc.setBackground(ink.rim());
            gc.fillOval(112, -28, 5, 2);
            gc.fillOval(121, -26, 4, 2);
            gc.setBackground(ink.eye());
            gc.fillOval(62, -33, 6, 6);
            gc.setBackground(ink.rim());
            gc.fillOval(65, -33, 2, 2);
        } finally {
            gc.setTransform(null);
            gc.setLineWidth(1);
            t.dispose();
        }
    }

    /** Where the bill tip ends up on screen for the given draw arguments (used to centre ripples). */
    static float[] billTip(float x, float y, float s, float headDeg) {
        double a = Math.toRadians(headDeg);
        double dx = BILL_TIP_X - PIVOT_X, dy = BILL_TIP_Y - PIVOT_Y;
        double rx = PIVOT_X + dx * Math.cos(a) - dy * Math.sin(a);
        double ry = PIVOT_Y + dx * Math.sin(a) + dy * Math.cos(a);
        return new float[] {x + (float) rx * s, y + (float) ry * s};
    }

    private static final Pattern TOKEN = Pattern.compile("[MLCZ]|-?\\d+(?:\\.\\d+)?");

    private static Path path(Device d, String svg) {
        Path p = new Path(d);
        Matcher m = TOKEN.matcher(svg);
        String cmd = "";
        float[] v = new float[6];
        while (m.find()) {
            String s = m.group();
            if (Character.isLetter(s.charAt(0))) {
                cmd = s;
                if (cmd.equals("Z")) {
                    p.close();
                }
                continue;
            }
            int n = cmd.equals("C") ? 6 : 2;
            v[0] = Float.parseFloat(s);
            for (int i = 1; i < n; i++) {
                m.find();
                v[i] = Float.parseFloat(m.group());
            }
            switch (cmd) {
                case "M" -> p.moveTo(v[0], v[1]);
                case "L" -> p.lineTo(v[0], v[1]);
                default -> p.cubicTo(v[0], v[1], v[2], v[3], v[4], v[5]);
            }
        }
        return p;
    }
}
