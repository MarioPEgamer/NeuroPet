package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.NeuroExtras;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * The lonely dance: one of them dances all alone, both fists beside the cheeks; the other one comes, wonders what that is, and then they dance it together, in step.
 * Pictures: tools_src/draw2/m_lonely.py; the movement: Roles, action/Role.java.
 */
final class Lonely {
    private Lonely() {}
    private static final Logger log = Logger.getLogger(Lonely.class.getName());
    private static final int IN = 8, ROUND = 24;                                 // the pictures: into the dance, then once to the left and to the right
    static final long STEP = 40, TURN = ROUND * STEP;
    /** What Neuro says to it; always with her English voice, whatever language they speak (Lang.spoken). */
    static final String VEDAL = "誰去跟 Vedal 說一下，我的 AI 有問題。";
    /** For the tests. */
    static volatile double chance = 1 / 1500.0, tells = 0.7;
    static volatile long GAP_MS = 15 * 60000L;
    static volatile Consumer<String> told = null;
    private static void tell(String s) { log.fine(s); Consumer<String> c = told; if (c != null) c.accept(s); }
    private static volatile long last = System.currentTimeMillis();

    static boolean on() { return NeuroCfg.on("Lonely"); }

    static final class Dancer extends Roles.Part {
        /** {@code zero}: when the first turn began; the same for all, so they stay in step. */
        volatile long zero, from = Long.MAX_VALUE, till = Long.MAX_VALUE;
        Dancer(int x, boolean right) { super(x); this.right = right; }
        /** Begins with the next turn (of those that began at zero), or at once. The arms are up when the turn starts. */
        void begin(long zero) {
            long now = System.currentTimeMillis(), up = IN * STEP;
            if (zero <= 0) this.zero = now + up;
            else this.zero = zero + Math.max(0, (now + up - zero + TURN - 1) / TURN) * TURN;
            right = false;
            from = this.zero;
        }
        void end() { long now = System.currentTimeMillis(); till = from == Long.MAX_VALUE ? 0 : from + Math.max(0, (now - from + TURN - 1) / TURN) * TURN; }
        long left() { return Math.max(0, till - System.currentTimeMillis()) + IN * STEP; }
        @Override public int picture(long now) {
            if (from == Long.MAX_VALUE) return 0;
            if (now >= till) { int k = IN - 1 - (int) ((now - till) / STEP); return k < 0 ? 0 : 1 + k; }
            if (now < from) { int k = IN - (int) ((from - now + STEP - 1) / STEP); return k < 0 ? 0 : 1 + k; }
            int i = (int) ((now - from) % TURN / STEP);
            if (!Frames.on()) i -= i % 3;
            return 1 + IN + i;
        }
    }

    /** {@code who}: the one who is lonely (null: any). False: not now. */
    static boolean dance(Mascot who) {
        final Mascot n = Brain.first("Neuron"), e = Brain.first("Eviling");
        if (n == null && e == null || !Roles.possible()) return false;
        final Mascot a = Roles.girl(who) ? who : n == null ? e : e == null ? n : Brain.rnd.nextDouble() < 0.65 ? n : e, b = a == e ? n : e;
        if (Brain.left(a)) return false;
        return Roles.start("Lonely", () -> {
            last = System.currentTimeMillis();
            double big = Songs.scaling();
            int far = (int) (128 * big), x = Roles.middle(Collections.singletonList(a), (int) (90 * big));
            final Dancer d = new Dancer(x, a.isLookRight());
            tell("alone " + Brain.base(a.getImageSet()));
            Roles.gather(one(a, d), 20000);
            d.begin(0);
            Roles.pause(1500);
            boolean neuro = a != e;
            if (neuro && Brain.rnd.nextDouble() < tells) { tell("vedal"); Brain.sayCategory(a, "lonely.vedal", true); }
            else Brain.sayCategory(a, "lonely.start", true);
            Roles.pause(5200);
            boolean comes = b != null && !Brain.left(b) && !b.isDragging() && !Petting.isDown(b) && !NeuroExtras.isBusy(b) && (Brain.interruptible(b) || !Brain.protectedBehavior(Brain.behaviorName(b)));
            if (!comes) { Roles.pause(4200); lower(d); return; }
            java.awt.Rectangle w = Cookie.area(a);
            int side = b.getAnchor().x >= x ? 1 : -1;                                // she comes from where she is
            if (x + side * (far + (int) (70 * big)) > w.x + w.width || x + side * (far + (int) (70 * big)) < w.x) side = -side;
            final Dancer o = new Dancer(x + side * far, side < 0);
            tell("comes " + Brain.base(b.getImageSet()));
            Roles.gather(one(b, o), 20000);
            Roles.pause(500);
            Brain.sayCategory(b, "lonely.what", true);
            wait(b, 3600);
            Mascot t = Brain.first("Tuteling");                                     // on the other side, when it is not far
            Dancer s = null;
            int tx = x - side * (int) (104 * big);
            if (t != null && !Brain.left(t) && !t.isDragging() && Brain.onFloor(t) && Brain.interruptible(t) && Math.abs(t.getAnchor().x - tx) < 420 * big && tx > w.x + 50 * big && tx < w.x + w.width - 50 * big) s = new Dancer(tx, t.getAnchor().x < tx);
            o.begin(d.zero);
            tell("together");
            Brain.sayCategory(b, "lonely.join", true);
            if (s != null) {
                final Dancer u = s; final Mascot v = t;
                try { Roles.gather(one(v, u), 9000); u.begin(d.zero); tell("turtle"); Brain.aside(v, "lonely.join"); } catch (Roles.Over x2) { Roles.without(v); s = null; }
            }
            Roles.pause(9000);
            d.end(); o.end(); if (s != null) s.end();
            Roles.pause(Math.max(d.left(), o.left()));
            for (Mascot m : new Mascot[]{a, b}) { Brain.Life l = Brain.life(m); l.mood = Math.min(100, l.mood + 6); l.boredom = 0; }
            Brain.later(150, () -> Brain.actSoon(a, 4, "HeartHeartHeart", "Wink"));
            last = System.currentTimeMillis();
            tell("done");
        });
    }
    private static Map<Mascot, Roles.Part> one(Mascot m, Roles.Part p) { Map<Mascot, Roles.Part> r = new LinkedHashMap<Mascot, Roles.Part>(); r.put(m, p); return r; }
    private static void lower(Dancer d) throws Roles.Over, InterruptedException { d.end(); Roles.pause(d.left()); last = System.currentTimeMillis(); tell("done"); }
    private static void wait(Mascot m, long most) throws Roles.Over, InterruptedException {
        long end = System.currentTimeMillis() + most;
        Roles.pause(1500);
        while (Brain.midTalk(m) && System.currentTimeMillis() < end) Roles.pause(100);
        Roles.pause(250);
    }

    // ------------------------------------------------------------ by themselves, by word, from the menu

    /** Once in a second. */
    static void tick(long now) {
        if (now - last < GAP_MS || NewYear.close() || !on() || Brain.rnd.nextDouble() >= chance || !Roles.possible() || Brain.quiet() || Brain.gameMode() || Brain.floorTaken() || Desktop.foregroundFullscreen()) return;
        Mascot n = Brain.first("Neuron"), e = Brain.first("Eviling"), m = n == null || e != null && Brain.rnd.nextDouble() < 0.35 ? e : n;
        if (m != null && free(m)) dance(m);
    }
    private static boolean free(Mascot m) { return !Brain.left(m) && Brain.onFloor(m) && Brain.interruptible(m) && !Petting.isDown(m) && !Brain.life(m).sulking(); }

    private static final Pattern DANCE = Pattern.compile("(?:孤單|孤獨|寂寞|lonely).{0,3}(?:舞|搖)|長夜月(?:搖|舞)|\\blonely\\s*danc|ぼっち.{0,3}(?:ダンス|踊)|(?:孤独|寂しい).{0,3}(?:ダンス|踊)|외로운\\s*(?:춤|댄스)", Pattern.CASE_INSENSITIVE),
        TELL = Pattern.compile("\\b(?:some\\s?one|somebody)\\s+tells?\\s+vedal\\b|\\bproblem\\s+with\\s+(?:my|your|her)\\s+ai\\b|(?:跟|告訴|通知|叫).{0,3}vedal.{0,10}(?:ai|問題|壞)", Pattern.CASE_INSENSITIVE),
        TALK = Pattern.compile("為什麼|什麼是|不要|別|不想|\\b(?:don'?t|why|what is)\\b", Pattern.CASE_INSENSITIVE);
    /** "dance", "vedal" or null. */
    static String wish(String text) {
        if (text == null || text.length() > 60) return null;
        String s = S2T.convert(When.half(text));
        if (TALK.matcher(s).find()) return null;
        return DANCE.matcher(s).find() ? "dance" : TELL.matcher(s).find() ? "vedal" : null;
    }
    static void command(Intent in, Mascot asked) {
        if ("vedal".equals(wish(in.text))) { Mascot n = Brain.first("Neuron"); if (n != null) { Brain.sayCategory(n, "lonely.vedal", true); return; } }
        Mascot w = in.who == null ? null : Brain.first(in.who);
        ask(w != null ? w : null, asked);
    }
    static void ask(Mascot who, Mascot speaker) {
        if (dance(who)) return;
        Mascot s = speaker != null ? speaker : who;
        if (s != null) Brain.sayCategory(s, "reply.unknown", true);
    }
}
