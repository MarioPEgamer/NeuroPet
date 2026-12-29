package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.Mascot;
import java.awt.Point;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * She was carried and is let go. Put down gently (the hand hardly moves, and there is ground close under her feet) costs nothing, and she just stands there;
 * thrown, or dropped from high up, it costs mood and affection as before. Called with the engine's lock, once in each of its steps.
 */
public final class PutDown {
    private PutDown() {}
    private static final Logger log = Logger.getLogger(PutDown.class.getName());
    /** The pointer's way in one step (40 ms) up to which it is no throw; how far she may fall; up to where she lands on her feet without a bump. */
    static final double SLOW = 12;
    static final int LOW = 90, SOFT = 45;
    private static final class Way { Point from; boolean fast; int steps; }
    private static final Map<Mascot, Way> ways = Collections.synchronizedMap(new WeakHashMap<Mascot, Way>());
    /** For the tests: how the last one ended. */
    static volatile String last = "";

    static void begin(Mascot m) {
        Way w = new Way();
        w.from = new Point(m.getAnchor());
        com.group_finity.mascot.environment.Location c = m.getEnvironment().getCursor();
        w.fast = Math.hypot(c.getDx(), c.getDy()) > SLOW;
        ways.put(m, w);
    }

    static void forget(Mascot m) { ways.remove(m); }

    /** True: she has another behavior now, the old one must not go on. */
    public static boolean step(Mascot m, String behavior) {
        if (ways.isEmpty()) return false;
        Way w = ways.get(m);
        if (w == null) return false;
        try {
            if (m.isDragging()) { ways.remove(m); return false; }                           // caught again on the way: nothing has happened
            Point p = m.getAnchor();
            int fell = p.y - w.from.y;
            if (fell > LOW || w.fast && Math.hypot(p.x - w.from.x, fell) > 24) { ways.remove(m); last = "thrown"; Brain.onUserThrow(m); return false; }
            boolean floor = Brain.onFloor(m);
            if (!floor && behavior.equals("Thrown") && !m.getEnvironment().getWall().isOn(p) && ++w.steps < 100) return false;
            ways.remove(m);
            last = "gentle";
            Brain.touch(Brain.life(m));
            if (floor && fell <= SOFT && behavior.equals("Thrown")) { m.setBehavior(Main.getInstance().getConfiguration(m.getImageSet()).buildBehavior("StandUp")); return true; }
        } catch (Throwable t) { ways.remove(m); log.log(Level.FINE, "put down", t); }
        return false;
    }
}
