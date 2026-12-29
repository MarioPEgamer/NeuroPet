package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** 「陪我專心 25 分鐘」: they sit down and are quiet for so long; then one of them comes and says that it is time for a rest. */
final class Focus {
    private Focus() {}
    private static final Logger log = Logger.getLogger(Focus.class.getName());
    /** Test hook: how long a minute is. */
    static volatile long minute = 60000;
    static volatile boolean noCards = false;
    static final int USUAL = 25, REST = 5;

    private static volatile long until = 0, rest = 0;
    private static volatile int last = USUAL;
    private static volatile String who = "Neuron";
    private static volatile Toast card = null;

    static boolean on() { return until > 0; }
    static boolean resting() { return rest > 0; }
    /** Minutes that are left, at least 1. */
    static int left() { return on() ? (int) Math.max(1, Math.ceil((until - System.currentTimeMillis()) / (double) minute)) : 0; }

    static void start(int minutes, Mascot m) {
        last = minutes <= 0 ? USUAL : Math.min(240, minutes);
        close(); rest = 0;
        if (Songs.on()) Songs.stop();
        Brain.stopDancing();
        if (m == null) m = Brain.first(who);
        if (m == null) { List<Mascot> all = Brain.mascots(); if (all.isEmpty()) return; m = all.get(0); }
        who = Brain.base(m.getImageSet());
        for (Mascot o : Brain.mascots()) { if (o != m) Brain.shutUp(o); Brain.life(o).cooldownUntil = 0; Brain.life(o).boredom = 0; }
        until = System.currentTimeMillis() + last * minute;
        Brain.sayCategory(m, "focus.start", true);
        for (Mascot o : Brain.mascots()) Brain.actSoon(o, 6, "SitDown", "LieDown");
        String end = new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date(until));
        if (!noCards) Toast.show(NeuroUi.face(m), "陪你專心", last + " 分鐘，到 " + end + " 為止", NeuroSettings.ACCENT);
        log.info("focus: " + last + " min");
    }

    /** Enough of it before the time is up. */
    static void stop(Mascot m) {
        boolean was = on() || resting();
        until = rest = 0;
        close();
        if (was && m != null) Brain.sayCategory(m, "focus.stop", true);
    }
    private static void close() { Toast t = card; card = null; if (t != null) t.shut(); }

    private static long counted = 0;                                   // the last minute that is in the diary; those of a round that was broken off count too
    /** Every second. */
    static void tick(long now) {
        if (until > 0) { if (counted == 0) counted = now; while (now - counted >= minute - Math.min(1500, minute / 20) && now <= until + minute) { counted += minute; Diary.count("focus"); } } else counted = 0;
        if (until > 0 && now >= until) {
            until = 0; counted = 0; Diary.count("rounds");
            tell("focus.done");
            ask("時間到，休息一下吧", "專心了 " + last + " 分鐘", new String[]{"休息 " + REST + " 分鐘", "再一輪", "不用了"}, k -> { if (k == 0) rest = System.currentTimeMillis() + REST * minute; else if (k == 1) start(last, null); });
        } else if (rest > 0 && now >= rest) {
            rest = 0;
            tell("remind.due.none");
            ask("休息時間結束", "要再專心 " + last + " 分鐘嗎？", new String[]{"再一輪", "今天先這樣"}, k -> { if (k == 0) start(last, null); });
        }
    }
    /** Test hook: the question that is on the screen. */
    static volatile java.util.function.IntConsumer asked = null;
    private static void ask(String title, String text, String[] buttons, final java.util.function.IntConsumer then) {
        close();
        asked = k -> { close(); asked = null; then.accept(k); };
        if (!noCards) card = Toast.card(NeuroUi.face(Brain.first(who)), title, Lang.t(text), null, NeuroSettings.ACCENT, buttons, k -> { java.util.function.IntConsumer a = asked; if (a != null) a.accept(k); });
    }

    /** A cookie for the user, for the work: it lies there until it is taken, or given to one of them. */
    private static void prize(Mascot m) throws InterruptedException {
        long end = System.currentTimeMillis() + 12000; Thread.sleep(700); while (Brain.midTalk(m) && System.currentTimeMillis() < end) Thread.sleep(100);
        if (Rps.on()) return;
        Cookie.Piece p = Cookie.drop(m.getAnchor().x + (m.isLookRight() ? 1 : -1) * 30 * Songs.scaling(), m.getAnchor().y - 62 * Songs.scaling(), null); if (p == null) return;
        p.yours = true; Bank.earned(1); Brain.sayCategory(m, "focus.cookie", true);
    }
    /** Comes to the mouse and says it. */
    private static void tell(final String what) {
        Mascot f = Brain.first(who);
        final Mascot m = f != null ? f : Brain.greeter();
        if (m == null) return;
        Thread t = new Thread(() -> {
            try {
                Brain.go(m, "ChaseMouse");
                if (NeuroCfg.on("RemindSound")) AudioOut.playWavBytes(Focus.class, AudioOut.chimeWav());
                long end = System.currentTimeMillis() + 5000;
                while (System.currentTimeMillis() < end && Brain.behaviorName(m).equals("ChaseMouse") && !Reminders.near(m)) Thread.sleep(100);
                Thread.sleep(400);
                Brain.sayCategory(m, what, true);
                if (what.equals("focus.done") && NeuroCfg.on("Cookies")) prize(m);
            } catch (Throwable e) { log.log(Level.WARNING, "focus", e); }
        }, "NeuroFocus");
        t.setDaemon(true);
        t.start();
    }

    /** What they do of their own accord meanwhile: sit, lie, look; nothing that runs about. */
    static double weight(String name) {
        if (name.startsWith("Sit") || name.equals("LieDown")) return 4;
        if (name.equals("StandUp")) return 0.4;
        if (Brain.protectedBehavior(name) && !name.startsWith("Fall") && !name.equals("Dragged") && !name.equals("Thrown")) return 0;
        return name.equals("ChaseMouse") || name.startsWith("Run") || name.startsWith("Dash") || name.startsWith("Jump") || name.startsWith("Climb") || name.startsWith("Crawl") ? 0 : 0.03;
    }

    private static final String WORK = "(?:專心|專注|讀書|念書|唸書|看書|工作|寫作業|寫功課|做事|趕工|趕稿)";
    private static final Pattern BEGIN = Pattern.compile("(?:陪|跟|和)(?:著)?我(?:們)?(?:一起)?[^，,。不]{0,4}" + WORK + "|(?:一起|來|開始)" + "(?:專心|專注|讀書|念書|唸書)|番茄鐘|番茄工作|專注(?:模式|計時)|專心(?:模式|計時|一下)?\\s*(?:\\d+|[一二兩三四五六七八九十半]+)\\s*(?:個)?\\s*(?:分|小時|鐘頭)"
            + "|\\bpomodoro\\b|\\bfocus (?:mode|timer|session|with me|for (?:\\d+|an?|half|one|two|ten|twenty|thirty|forty|sixty)\\b)|\\b(?:study|work) with me\\b|\\bkeep me company while i (?:work|study)"
            + "|ポモドーロ|集中(?:モード|タイマー)|一緒に(?:集中|勉強|作業|仕事)|뽀모도로|집중 ?(?:모드|타이머)|같이 ?(?:집중|공부|일하)", Pattern.CASE_INSENSITIVE),
        END = Pattern.compile("(?:結束|停止|取消|關掉|不要|不用|別)(?:再)?(?:陪我)?(?:專心|專注|番茄鐘|計時)|不(?:想)?專心了|專心(?:完|夠)了|\\b(?:stop|end|cancel|quit) (?:the )?(?:focus|pomodoro)|(?:集中|ポモドーロ).{0,4}(?:やめ|終わ|おわ)|(?:집중|뽀모도로).{0,4}(?:그만|끝|취소)", Pattern.CASE_INSENSITIVE),
        LEFT = Pattern.compile("還(?:有|要|剩)(?:下)?(?:多久|幾分)|剩(?:下)?(?:多久|幾分)|\\bhow (?:long|much time|many minutes)\\b.*\\b(?:left|remaining|more)\\b|あと(?:何分|どのくらい|どれくらい)|(?:얼마나|몇 분).{0,3}남", Pattern.CASE_INSENSITIVE);
    /** "start", "stop", "left" or null. */
    static String wish(String text) {
        if (text == null || text.length() > 80) return null;
        String s = S2T.convert(When.half(text));
        if (END.matcher(s).find()) return on() || resting() ? "stop" : null;
        if (on() && LEFT.matcher(s).find()) return "left";
        return BEGIN.matcher(s).find() ? "start" : null;
    }
    static void command(Intent in, Mascot m) {
        String w = wish(in.text);
        if ("stop".equals(w)) stop(m);
        else if ("left".equals(w)) { in.note = Lang.t("還有 " + left() + " 分鐘"); Brain.sayCategory(m, "doing.focus", true); }
        else { start(in.minutes, m); in.note = Lang.t(last + " 分鐘"); }
    }
}
