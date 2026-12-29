package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.NeuroExtras;
import com.group_finity.mascot.config.Configuration;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** The turtle hides in its shell and is pushed sideways: it slides like a curling stone (action/Slide.java). Here: how hard it was pushed, and what happens to those it meets. */
public final class Shell {
    private Shell() {}
    static final double SOFT = 9, HARD = 30;                          // pixels in a step
    static final int REACH = 62;
    private static final Map<Mascot, Double> pushed = Collections.synchronizedMap(new WeakHashMap<Mascot, Double>());
    private static final Map<Mascot, Long> hopped = Collections.synchronizedMap(new WeakHashMap<Mascot, Long>());
    /** Test hook: what happened. */
    static volatile java.util.function.Consumer<String> told = null;
    private static void tell(String s) { java.util.function.Consumer<String> c = told; if (c != null) c.accept(s); }

    /** It is pushed; v: pixels in a step (25 in a second). Called with the engine's lock. */
    static boolean push(Mascot m, double v, boolean says) {
        try {
            Configuration c = Main.getInstance().getConfiguration(m.getImageSet());
            if (!NeuroCfg.on("ShellSlide") || c == null || !c.getBehaviorNames().contains("ShellSlide") || !Brain.onFloor(m)) return false;
            double big = Songs.scaling();
            pushed.put(m, Math.signum(v) * Math.max(SOFT, Math.min(HARD, Math.abs(v) / big)) * big);
            m.setBehavior(c.buildBehavior("ShellSlide"));
            tell("start");
            Brain.touch(Brain.life(m));
            if (says && !Brain.quiet() && Brain.rnd.nextDouble() < 0.6) Brain.aside(m, "slide.start");
            return true;
        } catch (Throwable t) { return false; }
    }
    /** For the action: how fast it begins. */
    public static double push(Mascot m) { Double v = pushed.remove(m); return v == null ? SOFT : v; }

    /** Does it meet somebody on its way? Its speed afterwards. */
    public static double meets(Mascot m, double x, double v) {
        double big = Songs.scaling();
        if (Math.abs(v) < 2 * big) return v;
        long now = System.currentTimeMillis();
        for (final Mascot o : Brain.mascots()) {
            if (o == m || o.isDragging() || !Brain.onFloor(o) || Math.abs(o.getAnchor().y - m.getAnchor().y) > 12 * big) continue;
            double d = (o.getAnchor().x - x) * Math.signum(v);
            if (d < 0 || d > REACH * big + Math.abs(v) * 0.5) continue;
            Long t = hopped.get(o);
            if (t != null && now - t < 1500) continue;
            hopped.put(o, now);
            String set = Brain.base(o.getImageSet());
            if (set.equals("Tuteling")) {                                    // one stone hits the other: that one slides on
                if (Brain.interruptible(o) && push(o, v * 0.8, false)) { tell("stone"); return v * 0.2; }
                continue;
            }
            if (Brain.interruptible(o)) {
                NeuroExtras.hop(o, Math.signum(v) * Math.min(7, 2 + Math.abs(v) / big * 0.2) * big, -13 * big);
                Brain.touch(Brain.life(o));
                if (!Brain.quiet()) Brain.later(350, () -> Brain.aside(o, "slide.hit"));
            }
            tell("hit " + set);
            return -0.62 * v;
        }
        return v;
    }
    public static void bumped(Mascot m) { tell("bump"); }
    /** Over the edge of a window: it keeps its speed. */
    public static void falls(Mascot m, double v) { tell("falls"); NeuroExtras.flies(m, v, 0); }
    public static void rests(Mascot m) { tell("end"); if (!Brain.quiet() && Brain.rnd.nextDouble() < 0.6) Brain.later(700, () -> Brain.aside(m, "slide.end")); }
}
