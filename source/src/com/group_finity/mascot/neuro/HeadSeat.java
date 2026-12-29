package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.action.Ride;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** The turtle sometimes jumps on the head of one of the girls, just like that, sits there for a while and hops down again (action/Ride.java; she: action/Carry.java). With a song it is Songs that tells both of them what to do. */
public final class HeadSeat {
    private HeadSeat() {}
    private static final Logger log = Logger.getLogger(HeadSeat.class.getName());
    private static final int NONE = 0, COMES = 1, SITS = 2, LEAVES = 3;
    private static final double BEAT = 0.95;                               // seconds: how slowly they rock
    /** For the tests: how likely in one second, and how long between two times. */
    static volatile double chance = 1 / 150.0; static volatile long GAP_MS = 180000, STAY_MS = 14000;
    static volatile Consumer<String> told = null;
    private static void tell(String s) { log.fine(s); Consumer<String> c = told; if (c != null) c.accept(s); }

    private static Mascot rider, girl;                                     // lock: the class
    private static int phase = NONE;
    private static long since = 0, until = 0, last = System.currentTimeMillis();
    private static double shown; private static long shownAt;

    static boolean on() { return NeuroCfg.on("HeadHop"); }
    static synchronized boolean busy() { return phase != NONE; }

    // ------------------------------------------------------------ for the two actions

    /** On whose head? Null: nobody's any more. */
    public static synchronized Mascot mount(Mascot turtle) {
        if (phase == NONE || rider != turtle) return null;
        if (phase == LEAVES || carries(girl)) return girl;
        if (phase == SITS && Brain.onFloor(girl) && !girl.isDragging() && !Brain.behaviorName(girl).equals("Dragged")) { leave(); return girl; }        // she does something else now: down again
        return null;
    }
    private static boolean carries(Mascot m) { return Brain.behaviorName(m).equals("Carry"); }
    public static synchronized boolean carried(Mascot her) { return girl == her && (phase == COMES || phase == SITS); }
    public static synchronized boolean leaves(Mascot turtle) { return rider == turtle && phase == LEAVES; }
    /** It has come down on her head and is steady. */
    public static synchronized void seated(Mascot turtle) {
        if (rider != turtle || phase != COMES) return;
        phase = SITS; since = System.currentTimeMillis(); shownAt = 0; until = since + (long) (STAY_MS * (0.7 + 0.8 * Brain.rnd.nextDouble()));
        front();
        tell("sits " + Brain.base(girl.getImageSet()));
        final Mascot g = girl, t = rider;
        if (!Brain.quiet()) { Brain.later(300, () -> Brain.aside(g, "head.up")); if (Brain.rnd.nextDouble() < 0.5) Brain.later(1200, () -> Brain.inTurn(t, 14, () -> { if (busy()) Brain.aside(t, "head.up"); })); }
    }
    /** It stands on the floor again. */
    public static synchronized void down(Mascot turtle) { if (rider == turtle && phase == LEAVES) { tell("down"); end(); } }
    /** The same moment for both, so that they move as one; before it sits: 0. */
    public static synchronized double beat() {
        if (phase != SITS && phase != LEAVES) return 0;
        long n = System.nanoTime();
        if (shownAt == 0 || n - shownAt > 15000000L) { shown = (System.currentTimeMillis() - since) / 1000.0 / BEAT; shownAt = n; }
        return shown;
    }
    public static synchronized boolean sits() { return phase == SITS; }

    /** The turtle before her, not behind her hair. */
    private static void front() { final Mascot t = rider, g = girl; Brain.later(0, () -> { if (t != null && g != null) Songs.before(t, g); }); }
    private static void leave() { if (phase != SITS && phase != COMES) return; phase = LEAVES; until = System.currentTimeMillis() + 5000; tell("leaves"); }
    private static void end() { phase = NONE; rider = girl = null; last = System.currentTimeMillis(); }
    /** Something else begins: a song. */
    static synchronized void stop() { if (phase != NONE) { tell("stop"); end(); } }

    // ------------------------------------------------------------ when

    /** Once in a second. */
    static void tick(long now) {
        synchronized (HeadSeat.class) {
            if (phase != NONE) {
                front();
                boolean gone = Brain.left(rider) || Brain.left(girl) || !Brain.behaviorName(rider).equals("Ride") && now - since > 1500;
                if (gone || phase == COMES && now - since > 9000 || phase == LEAVES && now > until) { tell("over"); end(); }
                else if (phase == SITS && (now > until || Focus.on() || !on())) leave();
                return;
            }
            if (now - last < GAP_MS) return;
        }
        if (!on() || Focus.on() || Songs.on() || Brain.gameMode() || Brain.rnd.nextDouble() >= chance) return;
        Mascot t = Brain.first("Tuteling");
        if (t == null || !free(t)) return;
        Mascot best = null; double d = 520 * Songs.scaling();
        for (Mascot m : Brain.mascots()) {
            if (!girl(m) || !free(m) || Brain.life(m).sulking() || Math.abs(m.getAnchor().y - t.getAnchor().y) > 8) continue;
            double e = Math.abs(m.getAnchor().x - t.getAnchor().x) * (0.4 + Brain.rnd.nextDouble());                                             // mostly the nearer one
            if (e < d) { d = e; best = m; }
        }
        if (best != null) jump(t, best);
    }
    private static boolean girl(Mascot m) { return m.getImageSet().matches("Neuron|Eviling|Weuron"); }
    private static boolean free(Mascot m) { return !Brain.left(m) && Brain.onFloor(m) && Brain.interruptible(m) && !Petting.isDown(m); }

    /** The lock of the engine first, then ours: the engine holds its own while the two actions ask here, and the other way round both would wait for each other for good. */
    static boolean jump(final Mascot t, final Mascot her) {
        synchronized (her.engineLock()) { synchronized (HeadSeat.class) {
            if (phase != NONE || Songs.on() || !Brain.onFloor(t) || !Brain.onFloor(her) || Songs.sings(her)) return false;
            if (!Brain.actNow(her, "Carry")) return false;
            rider = t; girl = her; phase = COMES; since = System.currentTimeMillis();
        } }
        tell("jumps " + Brain.base(her.getImageSet()));
        Brain.later(320, () -> { synchronized (t.engineLock()) { synchronized (HeadSeat.class) { if (phase == COMES && rider == t) { if (Brain.actNow(t, "Ride")) front(); else { tell("cannot"); end(); } } } } });
        return true;
    }

    // ------------------------------------------------------------ by word

    private static final String T = "(?:烏龜|乌龟|vedal|tutel|turtle|兔兔|亀|カメ|거북이)", HEAD = "(?:頭上|頭頂|頭)";
    private static final Pattern WISH = Pattern.compile(T + ".{0,6}(?:跳|坐|爬|站|趴).{0,8}" + HEAD + "|(?:跳|坐|爬|站|趴)(?:到|上|在).{0,8}" + HEAD + "|\\b(?:jump|hop|sit|climb|get)\\b.{0,14}\\b(?:on|onto|up)\\b.{0,14}\\bhead\\b|頭に(?:乗|の)|머리 ?(?:위)?에 ?(?:올라|앉)", Pattern.CASE_INSENSITIVE),
        NOT = Pattern.compile("不要|別|不准|為什麼|怎麼|嗎|？|\\?|我.{0,2}頭|\\b(?:don'?t|not|never|why|my)\\b", Pattern.CASE_INSENSITIVE);
    static boolean wish(String text) { if (!on() || text == null || text.length() > 40) return false; String s = S2T.convert(When.half(text)); return WISH.matcher(s).find() && !NOT.matcher(s).find(); }
    /** The user wants it: as soon as both of them are on the floor. {@code who}: on whose head, or null. */
    static void command(final String who, final Mascot asked) {
        final Mascot t = Brain.first("Tuteling");
        Mascot her = who != null && !who.equals("Tuteling") ? Brain.first(who) : asked != null && girl(asked) ? asked : null;
        if (her == null) { double d = 1e9; for (Mascot m : Brain.mascots()) if (girl(m) && t != null && Math.abs(m.getAnchor().x - t.getAnchor().x) < d) { d = Math.abs(m.getAnchor().x - t.getAnchor().x); her = m; } }
        if (t == null || her == null) { Mascot m = asked != null ? asked : her; if (m != null) Brain.sayCategory(m, "reply.unknown", true); return; }
        soon(t, her, 40);
    }
    private static void soon(final Mascot t, final Mascot her, final int tries) {
        if (jump(t, her) || tries <= 0 || Songs.on() || busy() && rider != t) return;
        if (!busy()) for (Mascot m : new Mascot[]{t, her}) if (!Brain.onFloor(m)) Brain.letGo(m);
        Brain.later(300, () -> soon(t, her, tries - 1));
    }
    /** Of the menu of the turtle. */
    static boolean possible() { for (Mascot m : Brain.mascots()) if (girl(m)) return on() && !busy(); return false; }
    /** Whom the turtle covers: the text belongs above it. */
    static synchronized Mascot above(Mascot m) { return phase == SITS && girl == m && Ride.up(rider) ? rider : null; }
}
