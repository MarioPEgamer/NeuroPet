package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.NeuroExtras;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Temporary clones. While 「暫時分身」 is on, everything the split animations produce is temporary: after a while it says goodbye
 * and fades away. A clone never splits again, and it does not leave while it is being held, hugged, paused or has its menu open.
 */
public final class Clones {
    private static final Logger log = Logger.getLogger(Clones.class.getName());
    private static final Random rnd = new Random();
    static final int FADE_MS = 1000;

    private static final class Clone {
        long born; final double affinity; volatile boolean leaving;
        Clone(long born, double affinity) { this.born = born; this.affinity = affinity; }
    }
    private static final Map<Mascot, Clone> clones = new LinkedHashMap<Mascot, Clone>();

    private Clones() {}

    public static boolean isClone(Mascot m) { synchronized (clones) { return clones.containsKey(m); } }
    public static int count() { synchronized (clones) { return clones.size(); } }

    private static long lifeMs() { return Math.max(1, NeuroCfg.i("TempCloneSeconds")) * 1000L; }

    // ------------------------------------------------------------ may it split?

    /** Why this mascot cannot split right now (zh-TW, for tooltips), or null when it can. */
    public static String blockReason(Mascot m) {
        if (!NeuroCfg.on("TempClones"))
            return Boolean.parseBoolean(Main.getInstance().getProperties().getProperty("Breeding", "true")) ? null : "設定裡的「分裂／複製」和「暫時分身」都關著";
        if (isClone(m)) return "分身不能再分身";
        int max = Math.max(1, NeuroCfg.i("TempCloneMax"));
        return count() >= max ? "已經有 " + max + " 隻暫時分身了（上限可以在設定裡改）" : null;
    }

    /** Asked by the engine's Breed action at the moment the newborn would appear. */
    public static boolean mayBreed(Mascot parent) { return blockReason(parent) == null; }

    /** Test hook: nobody splits of its own accord. */
    public static volatile boolean mockNoNatural = false;

    /** True when the split animation would lead to nothing although clones are allowed, so the engine should not pick it. */
    public static boolean pointless(Mascot m) { return mockNoNatural || NeuroCfg.on("TempClones") && blockReason(m) != null; }

    // ------------------------------------------------------------ life of a clone

    /** Called by the engine's Breed action for every newborn, just before it is put on the screen. */
    public static void born(Mascot parent, final Mascot child) {
        try {
            if (!NeuroCfg.on("TempClones")) return;
            Brain.Life p = Brain.life(parent), c = Brain.life(child);
            c.affinity = p.affinity;
            c.mood = p.mood;
            synchronized (clones) { clones.put(child, new Clone(System.currentTimeMillis(), c.affinity)); }
            Brain.later(2200, () -> { if (isClone(child) && !Brain.quiet() && rnd.nextDouble() < 0.7) Brain.inTurn(child, 10, () -> { if (isClone(child)) Brain.sayCategory(child, "clone.hi", false); }); });
        } catch (Throwable t) { log.log(Level.WARNING, "clone born", t); }
    }

    /** Seconds until it disappears (0 = any moment), or null when it is no temporary clone. */
    public static Integer secondsLeft(Mascot m) {
        Clone c;
        synchronized (clones) { c = clones.get(m); }
        return c == null ? null : (int) Math.max(0, (c.born + lifeMs() - System.currentTimeMillis() + 999) / 1000);
    }

    /** 「分身消失」: all of them leave as soon as they are free. Returns how many there are. */
    public static int recall() {
        synchronized (clones) { for (Clone c : clones.values()) c.born = 0; return clones.size(); }
    }

    /** Once a second, from the brain. */
    static void tick(long now) {
        Map<Mascot, Clone> all;
        synchronized (clones) { if (clones.isEmpty()) return; all = new LinkedHashMap<Mascot, Clone>(clones); }
        for (Map.Entry<Mascot, Clone> e : all.entrySet()) {
            Mascot m = e.getKey();
            Clone c = e.getValue();
            if (m.getManager() == null) { if (now - c.born > 5000) forget(m); continue; }     // dismissed by the user (or not on the screen yet)
            if (c.leaving || now - c.born < lifeMs() || !free(m)) continue;
            if (original(null) == null) { forget(m); continue; }                               // everybody else was dismissed: this one stays, or the program would close
            leave(m, c);
        }
    }

    /** In the user's hand. (Looks at what it does; the engine's isDragging() mark can be out of date.) */
    private static boolean held(Mascot m) { return "Dragged".equals(Brain.behaviorName(m)) || Petting.isOn(m); }

    /**
     * Only real contact keeps it here: held by the user, in the middle of a hug or a throw, carrying a window, changing shape.
     * (Brain.interruptible() is stricter: it also protects asking for a hug or running to someone, which follow each other for minutes.)
     */
    private static boolean free(Mascot m) {
        return !held(m) && m.neuroAnimating() && !NeuroExtras.isBusy(m) && !Brain.contact(Brain.behaviorName(m)) && !Brain.isSpeaking(m) && !Brain.answering();      // finishes its sentence first
    }

    /** A mascot that is no clone (of this character, or any when null). */
    static Mascot original(String base) {
        for (Mascot m : Brain.mascots()) if (!isClone(m) && (base == null || base.equals(Brain.base(m.getImageSet())))) return m;
        return null;
    }

    private static boolean someoneLeaving() { synchronized (clones) { for (Clone c : clones.values()) if (c.leaving) return true; return false; } }

    private static void forget(Mascot m) { synchronized (clones) { clones.remove(m); } }

    private static void leave(final Mascot m, final Clone c) {
        final boolean alone = !someoneLeaving();                          // several at once: only one says goodbye
        c.leaving = true;
        if (Brain.onFloor(m)) {
            try { m.setBehavior(Main.getInstance().getConfiguration(m.getImageSet()).buildBehavior("StandUp")); }      // stops running to someone
            catch (Exception e) { log.log(Level.FINE, "clone stands still", e); }
        }
        NeuroExtras.markBusy(m, 20000);                                  // nobody starts a hug with it any more
        final boolean bye = alone && !Brain.quiet() && rnd.nextDouble() < 0.8 && Brain.takeFloor(m, true) && Brain.sayCategory(m, "clone.bye", false);
        final long start = System.currentTimeMillis();
        final long[] fade = {0};
        final Timer t = new Timer(40, null);
        t.addActionListener(e -> {
            try {
                long now = System.currentTimeMillis();
                if (m.getManager() == null) { t.stop(); forget(m); return; }
                if (held(m) || !m.neuroAnimating()) {                    // caught, or its menu is open: it stays until it is let go
                    t.stop();
                    m.neuroAlpha(255);
                    NeuroExtras.markBusy(m, 0);
                    c.leaving = false;
                    return;
                }
                if (bye && fade[0] == 0 && (now - start < 1600 || AudioOut.isPlaying(m) && now - start < 9000)) return;   // finishes its goodbye first
                if (fade[0] == 0) {
                    fade[0] = now;
                    Bubble b = Brain.life(m).bubble;
                    if (b != null) b.hide();
                }
                double p = (now - fade[0]) / (double) FADE_MS;
                if (p < 1) { m.neuroAlpha((int) Math.round(255 * (1 - p) * ((int) (p * 10) % 2 == 0 ? 1 : 0.55))); return; }     // flickers like a ghost
                t.stop();
                gone(m, c);
            } catch (Throwable x) { t.stop(); log.log(Level.WARNING, "clone leaves", x); }
        });
        SwingUtilities.invokeLater(t::start);
    }

    private static void gone(Mascot m, Clone c) {
        double gained = Brain.life(m).affinity - c.affinity;
        Mascot o = original(Brain.base(m.getImageSet()));
        if (o != null && gained > 0) Brain.life(o).affinity = Math.min(100, Brain.life(o).affinity + gained);      // petting the clone was not in vain
        forget(m);
        m.dispose();
    }
}
