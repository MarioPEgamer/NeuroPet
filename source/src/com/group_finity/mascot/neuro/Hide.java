package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Hide and seek: she sinks into the floor, and a little later a bit of her looks out from behind a window; the one who clicks her has found her.
 * Behind: she is always on top like everybody, but what lies within the window is not drawn (Smooth asks view()), so the click there goes to the window. Behaviour "Hide", action/Peek.java.
 */
public final class Hide {
    private Hide() {}
    private static final Logger log = Logger.getLogger(Hide.class.getName());
    static volatile long HINT_MS = 25000, WIN_MS = 75000, AWAY_MS = 2600;
    static final long SINK_MS = 520, RISE_MS = 900;
    /** Test hooks: what happened; the windows, the topmost first. */
    static volatile java.util.function.Consumer<String> told = null;
    static volatile java.util.function.Supplier<List<Rectangle>> mock = null;
    private static void tell(String s) { log.fine(s); java.util.function.Consumer<String> c = told; if (c != null) c.accept(s); }

    static final int SINK = 0, AWAY = 1, UP = 2, OUT = 3, BACK = 4;      // BACK: no window there, up again where she was
    static final int RIGHT = 0, LEFT = 1, TOP = 2;
    private static final class Spot {
        int phase = SINK, side; long since = System.currentTimeMillis(), wait, out, hinted; Point from; Object window; Rectangle at; double along;
        double seed = Math.random() * 9;
    }
    private static final Map<Mascot, Spot> spots = new WeakHashMap<Mascot, Spot>();          // lock: spots
    private static Spot of(Mascot m) { synchronized (spots) { return spots.get(m); } }
    public static boolean in(Mascot m) { return of(m) != null; }
    static boolean any() { synchronized (spots) { return !spots.isEmpty(); } }
    static boolean possible() { return (mock != null || com.sun.jna.Platform.isWindows() && NeuroCfg.on("Smooth")); }      // the original way of drawing cannot leave out what is behind the window

    // ------------------------------------------------------------ the windows

    private static List<Object[]> windows() {
        List<Object[]> l = new ArrayList<Object[]>(); java.util.function.Supplier<List<Rectangle>> k = mock;
        if (k != null) { int i = 0; for (Rectangle r : k.get()) l.add(new Object[]{i++, new Rectangle(r)}); return l; }
        try { Real.list(l); } catch (Throwable t) { log.log(Level.FINE, "windows", t); }
        return l;
    }
    /** Where it is now; null: closed, minimized or as large as the screen. */
    private static Rectangle place(Object w) {
        java.util.function.Supplier<List<Rectangle>> k = mock; if (k != null) { List<Rectangle> l = k.get(); int i = (Integer) w; return i < l.size() && l.get(i).width > 0 ? new Rectangle(l.get(i)) : null; }
        try { return Real.place(w); } catch (Throwable t) { return null; }
    }
    private static final class Real {
        static void list(List<Object[]> l) {
            Reach.Win.U.I.EnumWindows((w, d) -> { try { if (Reach.Win.usable(w) && Reach.Win.titled(w)) { Rectangle r = seen(w); if (r != null && r.width > 60 && r.height > 40) l.add(new Object[]{w, r}); } } catch (Throwable t) { log.log(Level.FINE, "window", t); } return true; }, null);
        }
        /** Without the invisible edge that Windows 10 has round every window. */
        private static Rectangle seen(com.sun.jna.Pointer w) {
            Rectangle r = Reach.Win.rect(w); if (r == null) return null; int[] v = new int[4];
            try { if (Reach.Win.D.I.DwmGetWindowAttribute(w, 9, v, 16) == 0 && v[2] > v[0]) { Rectangle q = new Rectangle(v[0], v[1], v[2] - v[0], v[3] - v[1]); if (r.contains(q) || Math.abs(q.width - r.width) < 24 && Math.abs(q.x - r.x) < 24) return q; } } catch (Throwable t) { log.log(Level.FINE, "edge", t); }
            return new Rectangle(r.x + 7, r.y, r.width - 14, r.height - 7);
        }
        static Rectangle place(Object o) { com.sun.jna.Pointer w = (com.sun.jna.Pointer) o; return Reach.Win.usable(w) ? seen(w) : null; }
    }

    /** A place where a bit of her can be seen: {window, rectangle, side, how far along}. Not where somebody else hides. */
    private static Object[] find(Mascot m) {
        double s = Songs.scaling(); boolean small = "Tuteling".equals(Brain.base(m.getImageSet())); List<Object[]> l = windows(), good = new ArrayList<Object[]>(); Rectangle a = Cookie.area(m);
        List<Rectangle> above = new ArrayList<Rectangle>(), taken = new ArrayList<Rectangle>(); synchronized (spots) { for (Map.Entry<Mascot, Spot> e : spots.entrySet()) if (e.getKey() != m && e.getValue().at != null) taken.add(strip(e.getValue().at, e.getValue().side, e.getValue().along, s)); }
        for (Object[] w : l) {
            Rectangle r = (Rectangle) w[1];
            for (int side = 0; side < 3; side++) {
                if (side == TOP ? r.width < 150 * s : r.height < 140 * s || r.width < 110 * s) continue;
                for (int k = 0; k < 7; k++) {
                    double along = side == TOP ? 60 * s + Math.random() * (r.width - 120 * s) : k == 0 ? r.height - 1 : 132 * s + Math.random() * (r.height - 136 * s);
                    if (side != TOP && r.y + along > a.y + a.height) along = a.y + a.height - r.y; if (side != TOP && along < 128 * s) continue;
                    Rectangle z = strip(r, side, along, s); boolean free = a.contains(z); for (Rectangle o : above) free &= !o.intersects(z); for (Rectangle o : taken) free &= !o.intersects(z);
                    if (free) { good.add(new Object[]{w[0], r, side, along}); break; }
                }
            }
            above.add(r);
        }
        return good.isEmpty() ? null : good.get(Brain.rnd.nextInt(good.size()));
    }
    /** What must be free for her to be seen there. */
    private static Rectangle strip(Rectangle r, int side, double along, double s) {
        if (side == TOP) return new Rectangle((int) (r.x + along - 44 * s), (int) (r.y - 66 * s), (int) (88 * s), (int) (64 * s));
        return new Rectangle(side == RIGHT ? r.x + r.width + 1 : (int) (r.x - 44 * s), (int) (r.y + along - 122 * s), (int) (43 * s), (int) (100 * s));
    }

    // ------------------------------------------------------------ the game

    /** {@code all}: everybody who is there; else only this one. */
    static void start(final Mascot m, boolean everybody) {
        if (!possible()) return;
        List<Mascot> l = new ArrayList<Mascot>(); for (Mascot x : Brain.mascots()) if ((everybody ? !Clones.isClone(x) : x == m) && !in(x) && !Brain.left(x) && !x.isDragging() && Roles.of(x) == null && !Songs.sings(x)) l.add(x);
        if (l.isEmpty()) return;
        Mascot says = l.contains(m) && Roles.girl(m) ? m : null; for (Mascot x : l) if (says == null && Roles.girl(x)) says = x;
        if (windows().isEmpty() || find(l.get(0)) == null) { if (says == null) for (Mascot x : Brain.mascots()) if (says == null && Roles.girl(x)) says = x; if (says != null) Brain.sayCategory(says, "hide.nowhere", true); tell("nowhere"); return; }
        final Mascot who = says; tell("start " + l.size());
        if (who != null) Brain.sayCategory(who, "hide.start", true);
        new Thread(() -> {
            try { Thread.sleep(600); long end = System.currentTimeMillis() + 9000; while (who != null && Brain.midTalk(who) && System.currentTimeMillis() < end) Thread.sleep(80); for (Mascot x : l) { go(x); Thread.sleep(350); } } catch (InterruptedException e) { }
        }, "NeuroHide").start();
    }
    private static void go(Mascot m) {
        if (Brain.left(m) || m.isDragging() || in(m)) return;
        Spot p = new Spot(); p.from = m.getAnchor(); synchronized (spots) { spots.put(m, p); }
        if (!Brain.actNow(m, "Hide")) { synchronized (spots) { spots.remove(m); } tell("no"); } else tell("hides " + m.getImageSet());
    }

    /** Every step of the engine while she plays: puts her where she hides. False: over. */
    public static boolean step(final Mascot m) {
        Spot p = of(m); if (p == null) return false;
        long now = System.currentTimeMillis(), t = now - p.since; double s = Songs.scaling();
        if (p.phase == SINK && t > SINK_MS) { p.phase = AWAY; p.since = now; p.wait = (long) (AWAY_MS * (0.6 + 0.6 * Math.random())); }
        else if (p.phase == AWAY && t > p.wait) {
            Object[] f = find(m); p.since = now;
            if (f == null) { p.phase = BACK; if (Roles.girl(m)) Brain.sayCategory(m, "hide.nowhere", true); tell("nowhere"); }
            else { p.window = f[0]; p.at = (Rectangle) f[1]; p.side = (Integer) f[2]; p.along = (Double) f[3]; p.phase = UP; p.out = now; p.hinted = now; tell("hidden " + m.getImageSet() + " " + "RLT".charAt(p.side)); }
        } else if (p.phase == BACK && t > SINK_MS) return end(m, false);
        else if (p.phase == UP && t > RISE_MS) { p.phase = OUT; p.since = now; }
        if (p.phase == UP || p.phase == OUT) {
            Rectangle r = place(p.window); if (r == null || r.width < 60 * s) { found(m, "window"); return false; }
            p.at = r; double k = shows(m, p, now); Point a;
            if (p.side == TOP) a = new Point((int) Math.round(r.x + Math.min(p.along, r.width - 40 * s)), (int) Math.round(r.y + top(m) * s - k * s));
            else { a = new Point((int) Math.round(p.side == RIGHT ? r.x + r.width + (k - 40) * s : r.x - (k - 40) * s), (int) Math.round(r.y + Math.min(p.along, r.height))); }
            m.setLookRight(p.side == RIGHT || p.side == TOP && p.seed > 4.5); m.setAnchor(a);
            if (now - p.out > WIN_MS) { if (Roles.girl(m)) Brain.sayCategory(m, "hide.win", true); tell("win " + m.getImageSet()); return end(m, true); }
            if (now - p.hinted > HINT_MS && now - p.out < WIN_MS - 8000) { p.hinted = now; tell("hint"); if (Roles.girl(m) && !Brain.floorTaken()) Brain.sayCategory(m, "hide.hint", true); }
        }
        return true;
    }
    private static double top(Mascot m) { return "Tuteling".equals(Brain.base(m.getImageSet())) ? 34 : 122; }
    /** How much of her looks out, in pixels of her picture: now a little more, now a little less. */
    private static double shows(Mascot m, Spot p, long now) {
        double t = (now - p.out) / 1000.0, w = 0.5 + 0.5 * Math.sin(t * 0.9 + p.seed), k = p.phase == UP ? Math.min(1, (now - p.since) / (double) RISE_MS) : 1; k = k * k * (3 - 2 * k); w = w * w * (3 - 2 * w);
        return k * (top(m) < 60 ? p.side == TOP ? 11 + 8 * w : 24 + 12 * w : p.side == TOP ? 36 + 22 * w : 20 + 13 * w) - (1 - k) * 4;
    }
    /** Seen: she comes out and falls down. */
    private static void found(final Mascot m, String how) { tell("found " + m.getImageSet() + " " + how); end(m, true); if (!"window".equals(how)) { Brain.shutUp(m); AudioOut.playWavBytes("found", AudioOut.chimeWav()); Diary.count("hide"); } Brain.later(150, () -> Brain.sayCategory(m, "hide.found", true)); }
    private static boolean end(final Mascot m, boolean falls) { synchronized (spots) { spots.remove(m); } if (falls) Brain.later(0, () -> Brain.actNow(m, "Fall")); return false; }
    /** The left button went down on her: true when that was it, then it is nothing else. */
    public static boolean click(Mascot m) { Spot p = of(m); if (p == null) return false; if (p.phase == UP || p.phase == OUT) found(m, "click"); return true; }
    /** She does something else now (told to, or closed). */
    static void tick() { List<Mascot> l; synchronized (spots) { l = new ArrayList<Mascot>(spots.keySet()); } for (Mascot m : l) { Spot p = of(m); if (p != null && System.currentTimeMillis() - p.since > 400 && !Brain.behaviorName(m).equals("Hide")) { synchronized (spots) { spots.remove(m); } tell("off " + Brain.behaviorName(m)); } } }

    // ------------------------------------------------------------ what is drawn

    /** {moved down so far, nothing of her below this y, or 0 and the window she is behind}; null: all of her as always. */
    static final class View { double down; int floor = Integer.MAX_VALUE; Rectangle behind; boolean nothing; }
    static View view(Mascot m) {
        Spot p = of(m); if (p == null) return null; View v = new View(); double k = Math.min(1, (System.currentTimeMillis() - p.since) / (double) SINK_MS); k = k * k;
        if (p.phase == AWAY) v.nothing = true;
        else if (p.phase == SINK || p.phase == BACK) { v.floor = p.from.y; v.down = (p.phase == SINK ? k : 1 - k) * 132 * Songs.scaling(); }
        else v.behind = p.at;
        return v;
    }
    /** Takes away what is not to be seen from a picture that lies at (x, y). */
    static void cut(View v, int[] px, int w, int h, int x, int y) {
        if (v.nothing) { java.util.Arrays.fill(px, 0); return; }
        for (int j = Math.max(0, v.floor == Integer.MAX_VALUE ? h : v.floor - y); j < h; j++) java.util.Arrays.fill(px, j * w, j * w + w, 0);
        Rectangle b = v.behind; if (b == null) return; int x0 = Math.max(0, b.x - x), x1 = Math.min(w, b.x + b.width - x); if (x1 <= x0) return;
        for (int j = Math.max(0, b.y - y); j < Math.min(h, b.y + b.height - y); j++) java.util.Arrays.fill(px, j * w + x0, j * w + x1, 0);
    }

    // ------------------------------------------------------------ by word

    private static final Pattern WISH = Pattern.compile("躲貓貓|捉迷藏|躲起來|\\bhide(?: and |-and-|&| & |n)seek\\b|\\bgo hide\\b|かくれんぼ|숨바꼭질", Pattern.CASE_INSENSITIVE), NOT = Pattern.compile("不要|別|不想|昨|以前|為什麼|\\b(?:don'?t|not|why|yesterday)\\b|しない|하지 ?마", Pattern.CASE_INSENSITIVE);
    static boolean wish(String text) { if (text == null || text.length() > 30) return false; String s = S2T.convert(When.half(text)); return WISH.matcher(s).find() && !NOT.matcher(s).find(); }
}
