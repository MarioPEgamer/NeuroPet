package com.group_finity.mascot.neuro;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Finds things in a picture of the screen that look as if one could sit on them: pictures, cards, buttons, bars and panels of web pages and games.
 * Only colours next to each other are compared; nothing is read or kept.
 */
final class Edges {
    /** From x1 to x2 the upper edge of something at row y; {@code bottom}: its lower edge ({@code closed}) or how far down it certainly goes. */
    static final class Box {
        int x1, x2, y, bottom;
        /** Left and right side and the lower edge can be seen too: there is something to climb and to hang from. */
        boolean closed;
        double score;
        int width() { return x2 - x1; }
        /** The same thing further down (or up). */
        Box at(int dy) { Box b = new Box(); b.x1 = x1; b.x2 = x2; b.y = y + dy; b.bottom = bottom + dy; b.closed = closed; b.score = score; return b; }
        boolean alike(Box b) { return Math.abs(y - b.y) <= 3 && Math.abs(x1 - b.x1) <= 12 && Math.abs(x2 - b.x2) <= 12; }
        @Override public String toString() { return x1 + ".." + x2 + " y=" + y + (closed ? " to " : " .. ") + bottom + String.format(" %.2f", score); }
    }

    static final int MIN = 112;                 // a sitting pet is about 84 wide, and something of the edge must stay in sight
    private static final int CLEAR = 16;        // so much two colours have to differ

    private final int[] p;
    private final int w, h;
    private final int[] rough;                  // per row: how many places up to here change sideways
    private static final ThreadLocal<int[]> SPARE = new ThreadLocal<int[]>();       // one search after the other can use the same

    Edges(int[] pixels, int w, int h) {
        this.p = pixels; this.w = w; this.h = h;
        int[] r = SPARE.get();
        if (r == null || r.length != w * h) SPARE.set(r = new int[w * h]);
        rough = r;
        for (int y = 0; y < h; y++) {
            int n = 0, o = y * w;
            for (int x = 1; x < w; x++) { if (diff(p[o + x], p[o + x - 1]) > 12) n++; rough[o + x] = n; }
        }
    }

    static int diff(int a, int b) {
        int r = Math.abs((a >> 16 & 255) - (b >> 16 & 255)), g = Math.abs((a >> 8 & 255) - (b >> 8 & 255)), l = Math.abs((a & 255) - (b & 255));
        return Math.max(r, Math.max(g, l));
    }
    private int at(int x, int y) { return p[Math.max(0, Math.min(h - 1, y)) * w + Math.max(0, Math.min(w - 1, x))]; }
    /** Does the picture change from above to below here? */
    private boolean level(int x, int y) { return diff(at(x, y - 1), at(x, y + 1)) > CLEAR; }
    private boolean upright(int x, int y) { return diff(at(x - 1, y), at(x + 1, y)) > CLEAR; }
    /** One colour (or a soft change) from x1 to x2 in this row? */
    private boolean plain(int y, int x1, int x2) {
        if (y < 0 || y >= h) return true;
        return rough[y * w + x2] - rough[y * w + x1] <= Math.max(2, (x2 - x1) * 5 / 100);
    }

    /** All of them, best first. {@code top}: nothing above this row; {@code covered}: places where our own windows hide the picture. */
    List<Box> find(int top, int low, List<Rectangle> covered) {
        List<Box> all = new ArrayList<Box>();
        for (int y = Math.max(3, top); y < Math.min(h - 4, low); y++) {
            int from = -1, gap = 0, gaps = 0;
            for (int x = 0; x <= w; x++) {
                boolean on = x < w && level(x, y);
                if (on) { if (from < 0) { from = x; gaps = 0; } gap = 0; continue; }
                if (from < 0) continue;
                gap++; gaps++;
                if (x < w && gap <= 2) continue;
                int to = x - gap;
                if (to - from >= MIN && gaps - gap <= (to - from) * 6 / 100) { Box b = judge(from, to, y, covered); if (b != null) all.add(b); }
                from = -1; gap = 0;
            }
        }
        Collections.sort(all, (a, b) -> Double.compare(b.score, a.score));
        List<Box> best = new ArrayList<Box>();
        for (Box b : all) {
            boolean seen = false;
            for (Box o : best) {
                int both = Math.min(b.x2, o.x2) - Math.max(b.x1, o.x1);
                if (Math.abs(b.y - o.y) <= 14 && both > Math.min(b.width(), o.width()) / 2) { seen = true; break; }
            }
            if (!seen) best.add(b);
            if (best.size() >= 24) break;
        }
        return best;
    }

    private Box judge(int x1, int x2, int y, List<Rectangle> covered) {
        for (Rectangle r : covered) if (r.intersects(x1, y - 2, x2 - x1, 5)) return null;
        // the row where the change is greatest is the first row of the thing
        long most = -1; int row = y;
        for (int r = y; r <= y + 1; r++) { long s = 0; for (int x = x1; x < x2; x += 3) s += diff(at(x, r - 1), at(x, r)); if (s > most) { most = s; row = r; } }
        boolean over = plain(row - 2, x1, x2) && plain(row - 4, x1, x2), under = plain(row + 1, x1, x2) || plain(row, x1, x2);
        if (!over && !under) return null;                                  // grass, leaves, letters
        boolean atLeft = x1 <= 3, atRight = x2 >= w - 4;
        int l = atLeft ? h : side(x1, row, -1), r = atRight ? h : side(x2, row, 1);
        // a thing on an empty page: left and right of it the page goes on
        boolean alone = false;
        if (over) {
            int page = at((x1 + x2) / 2, row - 3);
            boolean left = atLeft, right = atRight;
            for (int d = 6; d <= 30 && !left; d += 4) left = diff(at(x1 - d, row + 5), page) <= 8 && diff(at(x1 - d, row + 14), page) <= 8;
            for (int d = 6; d <= 30 && !right; d += 4) right = diff(at(x2 + d, row + 5), page) <= 8 && diff(at(x2 + d, row + 14), page) <= 8;
            int other = 0, n = 0;
            for (int x = x1 + 4; x < x2 - 4; x += 7) { n++; if (diff(at(x, row + 6), page) > 8 || diff(at(x, row + 3), page) > 8 || diff(at(x, row + 12), page) > 8) other++; }
            alone = left && right && other > n * 6 / 10;
        }
        boolean sides = l >= 22 && r >= 22;
        if (!sides && !alone) return null;
        if (atLeft && atRight && !over) return null;
        Box b = new Box();
        b.x1 = x1; b.x2 = x2; b.y = row;
        int deep = Math.min(h, row + Math.max(16, Math.min(l, r)));
        b.bottom = deep;
        if (sides && !atLeft && !atRight) for (int q = Math.min(h - 3, deep + 14); q > row + 26; q--) if (lower(x1, x2, q)) { b.bottom = q; b.closed = Math.min(l, r) >= (q - row) * 7 / 10; break; }
        double contrast = Math.min(1, most / Math.max(1.0, (x2 - x1) / 3.0) / 70);
        double size = x2 - x1 < 130 ? 0.7 : x2 - x1 > 900 ? 0.8 : 1;
        b.score = (0.35 + 0.65 * contrast) * size * (sides && alone ? 1.2 : 1) * (b.closed ? 1.1 : 1);
        return b;
    }

    /** How far down a side goes that starts near this corner (it may be a round one, then the side stands a little outside). */
    private int side(int x, int y, int out) {
        int best = 0;
        for (int d = -4; d <= 24; d++) {
            int c = x + d * out;
            if (c < 1 || c >= w - 1) continue;
            for (int s = y + 1; s <= y + 3 + Math.max(0, d); s += 4) {
                int miss = 0, q = s;
                while (q < h - 1 && miss <= 2) { if (upright(c, q)) miss = 0; else miss++; q++; }
                best = Math.max(best, q - miss - s);
            }
        }
        return best;
    }

    private boolean lower(int x1, int x2, int y) {
        int n = 0, on = 0;
        for (int x = x1 + 8; x < x2 - 8; x += 5) { n++; if (level(x, y)) on++; }
        return n > 0 && on >= n * 8 / 10;
    }

    private static final int[] ROWS = {-9, -5, -2, -3, -1, 0, 1, 2, 4, 8, 13, 19, 27, 37, 50, 66};

    /** What a thing looks like: some points of it and of the page just above, -1 where our own windows were in the way. Only to find it again when the page has moved. */
    static int[] look(int[] p, int w, int h, Box b, List<Rectangle> covered) {
        int step = Math.max(4, b.width() / 80), cols = (b.width() - 6) / step + 1;
        int[] r = new int[ROWS.length * cols];
        for (int j = 0; j < ROWS.length; j++) for (int i = 0; i < cols; i++) {
            int x = b.x1 + 3 + i * step, y = b.y + ROWS[j];
            r[j * cols + i] = y < 0 || y >= h || x >= w || b.closed && ROWS[j] > 0 && y >= b.bottom || hidden(x, y, covered) ? -1 : p[y * w + x] & 0xFFFFFF;
        }
        return r;
    }
    private static boolean hidden(int x, int y, List<Rectangle> covered) { for (Rectangle r : covered) if (r.contains(x, y)) return true; return false; }

    /** How far the thing has moved up or down since it looked like that, or Integer.MIN_VALUE when it is not to be found. */
    static int moved(int[] p, int w, int h, Box b, int[] look, List<Rectangle> covered, int most) {
        int cols = look.length / ROWS.length, step = Math.max(4, b.width() / 80), best = Integer.MIN_VALUE;
        double top = 0.86;
        for (int k = 0; k <= 2 * most; k++) {
            int dy = (k + 1) / 2 * (k % 2 == 0 ? 1 : -1), n = 0, same = 0;             // near ones first
            if (b.y + dy < 3 || b.y + dy > h - 4) continue;
            for (int t = 0; t < look.length; t++) {
                int q = (int) (t * 7919L % look.length);                              // here and there first, to give up soon
                if (look[q] < 0) continue;
                int x = b.x1 + 3 + q % cols * step, y = b.y + ROWS[q / cols] + dy;
                if (x >= w || y < 0 || y >= h || hidden(x, y, covered)) continue;
                n++;
                if (diff(p[y * w + x], look[q]) <= 14) same++;
                if (n == 40 && same < 24) break;
            }
            if (n < 40 || same <= n * top + 1e-9) continue;
            top = same / (double) n; best = dy;
            if (top > 0.995) break;
        }
        return best;
    }

    private static int light(int c) { return ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255)) / 10; }

    /**
     * Is there an upper edge of a thing at its place, and not the lower edge of the one above? The change from light to dark (or back) must go the same way as before.
     * Less than 0.55: no. {@code -1}: nothing to be seen of it.
     */
    static double still(int[] p, int w, int h, Box b, int[] look, List<Rectangle> covered) {
        double v = left(p, w, h, b, covered);
        if (v < 0.55 || look == null) return v;
        int cols = look.length / ROWS.length, step = Math.max(4, b.width() / 80), above = 2, below = 6, n = 0, same = 0;      // ROWS: two rows above the edge, one row below its first
        if (b.y < 2 || b.y > h - 3) return v;
        for (int i = 0; i < cols; i++) {
            int x = b.x1 + 3 + i * step, u = look[above * cols + i], d = look[below * cols + i];
            if (u < 0 || d < 0 || x >= w || hidden(x, b.y, covered)) continue;
            int was = light(d) - light(u), is = light(p[(b.y + 1) * w + x]) - light(p[(b.y - 2) * w + x]);
            if (Math.abs(was) < 10) continue;
            n++;
            if (was > 0 ? is > 3 : is < -3) same++;
        }
        return n >= 6 && same < n * 6 / 10 ? 0 : v;
    }

    /** Is the edge still there? Looks only where none of our own windows is in the way; {@code -1}: nothing to be seen of it. */
    static double left(int[] p, int w, int h, Box b, List<Rectangle> covered) {
        int n = 0, on = 0;
        for (int x = b.x1 + 2; x < b.x2 - 2; x += 3) {
            boolean hidden = false;
            for (Rectangle r : covered) if (r.contains(x, b.y)) { hidden = true; break; }
            if (hidden || b.y < 2 || b.y > h - 3) continue;
            n++;
            if (diff(p[(b.y - 1) * w + x], p[b.y * w + x]) > 11 || diff(p[(b.y - 2) * w + x], p[(b.y + 1) * w + x]) > 11) on++;
        }
        return n < 6 ? -1 : on / (double) n;
    }
}
