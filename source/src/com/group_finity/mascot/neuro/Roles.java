package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.awt.Rectangle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Several of them do something together: who stands where and shows what (action/Role.java). Only one such thing at a time. */
public final class Roles {
    private Roles() {}
    private static final Logger log = Logger.getLogger(Roles.class.getName());

    public abstract static class Part {
        public final int x;
        public volatile boolean right, there;
        Part(int x) { this.x = x; }
        /** Which picture now; 0: she just stands. */
        public abstract int picture(long now);
    }
    /** It could not go on: somebody was picked up, has gone, or has got something else to do. */
    static final class Over extends Exception { Over() { super(null, null, false, false); } }

    private static final Map<Mascot, Part> parts = new LinkedHashMap<Mascot, Part>();
    private static String play = null;                                     // the name of the behaviour; lock: parts
    private static volatile boolean busy = false;

    public static Part of(Mascot m) { synchronized (parts) { return parts.get(m); } }
    static boolean on() { return busy; }
    /** The others go on without this one. */
    static void without(Mascot m) { synchronized (parts) { parts.remove(m); } }
    static List<Mascot> cast() { synchronized (parts) { return new java.util.ArrayList<Mascot>(parts.keySet()); } }

    interface Script { void run() throws Exception; }
    /** Runs it in a thread of its own; afterwards everybody is free again. False: something else goes on. */
    static boolean start(final String name, final Script s) {
        synchronized (parts) { if (busy) return false; busy = true; play = name; parts.clear(); }
        Thread t = new Thread(() -> {
            try { s.run(); }
            catch (Over e) { log.fine(name + ": over"); }
            catch (InterruptedException e) { }
            catch (Throwable e) { log.log(Level.WARNING, name, e); }
            finally { synchronized (parts) { parts.clear(); play = null; busy = false; } }
        }, "Neuro" + name);
        t.setDaemon(true);
        t.start();
        return true;
    }

    /** Everybody to the place; back when all of them stand there. */
    static void gather(Map<Mascot, ? extends Part> all, long wait) throws Over, InterruptedException {
        synchronized (parts) { parts.putAll(all); }
        long end = System.currentTimeMillis() + wait;
        while (true) {
            boolean ready = true;
            for (Map.Entry<Mascot, ? extends Part> e : all.entrySet()) {
                Mascot m = e.getKey();
                if (Brain.left(m)) throw new Over();
                if (!Brain.behaviorName(m).equals(play)) {
                    ready = false;
                    e.getValue().there = false;
                    if (!Brain.onFloor(m)) Brain.letGo(m); else Brain.actNow(m, play);
                } else ready &= e.getValue().there;
            }
            if (ready) return;
            if (System.currentTimeMillis() > end) throw new Over();
            Thread.sleep(120);
        }
    }
    /** Time goes by; ends everything when one of them does something else. */
    static void pause(long ms) throws Over, InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (true) {
            for (Mascot m : cast()) if (Brain.left(m) || m.isDragging() || !Brain.behaviorName(m).equals(play)) throw new Over();
            long d = end - System.currentTimeMillis();
            if (d <= 0) return;
            Thread.sleep(Math.min(d, 60));
        }
    }

    /** Where the middle of them can be, so that nobody stands outside. {@code half}: how far they reach to each side. */
    static int middle(List<Mascot> l, int half) {
        long x = 0; for (Mascot m : l) x += m.getAnchor().x;
        Rectangle a = Cookie.area(l.get(0));
        return Math.max(a.x + half, Math.min(a.x + a.width - half, (int) (x / l.size())));
    }
    static boolean girl(Mascot m) { return m != null && m.getImageSet().matches("Neuron|Eviling|Weuron"); }
    /** May they be asked at all now? */
    static boolean possible() { return !busy && !Songs.on() && !Focus.on() && !HeadSeat.busy(); }
}
