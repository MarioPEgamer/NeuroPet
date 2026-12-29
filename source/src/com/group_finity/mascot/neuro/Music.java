package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Is the PC playing music, and where is its beat? Then they dance to it.
 * <p>
 * Windows knows how loud every program is at the moment (the small bars in its volume mixer). These numbers are all that is read here: how loud, nothing of the
 * sound itself. Nothing is recorded, kept or sent. While nothing plays it is one look every two seconds; about 60 numbers a second only while they look for the beat.
 */
public final class Music {
    private static final Logger log = Logger.getLogger(Music.class.getName());
    private Music() {}

    // ------------------------------------------------------------ which program is it?

    static final int NO = 0, PLAYER = 1, BROWSER = 2, OTHER = 3;
    private static Set<String> set(String s) { return new HashSet<String>(Arrays.asList(s.split(","))); }
    /** Programs one plays music with ("music" in the name is enough, too). */
    private static final Set<String> PLAYERS = set("spotify,foobar2000,aimp,musicbee,itunes,kkbox,tidal,cloudmusic,qqmusic,kugou,kwmusic,deezer,winamp,wmplayer,microsoft.media.player,dopamine,clementine,strawberry,"
        + "mediamonkey,audacious,quodlibet,qobuz,plexamp,roon,cider,nuclear,harmonoid,resso,soundcloud,streetvoice,mixxx,rhythmbox");
    private static final Set<String> BROWSERS = set("chrome,msedge,firefox,brave,opera,opera_gx,vivaldi,arc,iexplore,chromium,waterfox,librewolf,thorium,zen,floorp,browser,comet,whale");
    /** People talking with each other. */
    private static final Set<String> CALLS = set("discord,discordcanary,discordptb,teams,ms-teams,zoom,skype,slack,webex,ciscocollabhost,telegram,line,whatsapp,whatsapp.root,signal,viber,wechat,weixin,kakaotalk,qq,teamspeak3,ts3client_win64,mumble");

    static int kind(String program) {
        String p = program == null ? "" : program.toLowerCase(Locale.ROOT).trim();
        if (p.endsWith(".exe")) p = p.substring(0, p.length() - 4);
        if (p.isEmpty() || CALLS.contains(p)) return NO;
        if (PLAYERS.contains(p) || p.contains("music")) return PLAYER;
        return BROWSERS.contains(p) ? BROWSER : OTHER;
    }

    private static final Pattern TITLED = Pattern.compile("youtube music|spotify|kkbox|soundcloud|apple music|\\btidal\\b|bandcamp|line music|streetvoice|網易雲|qq音樂|\\bm/?v\\b|official (?:music |lyrics? |hd |4k )?(?:audio|video|visuali[sz]er)"
        + "|music video|\\blyrics?\\b|歌詞|歌词|\\blo-?fi\\b|playlist|歌單|歌单|播放清單|\\bkaraoke\\b|\\bremix\\b|\\bost\\b|\\bbgm\\b|\\bfeat\\.|\\bft\\.|翻唱|歌ってみた|演唱會|演唱会|音樂|音乐|音楽|뮤직비디오|가사|노래", Pattern.CASE_INSENSITIVE);

    /** Does this title of a web page sound like music? */
    static boolean titled(String title) { return title != null && TITLED.matcher(title).find(); }

    private static final Pattern TALKED = Pattern.compile("twitch|gameplay|let'?s play|walkthrough|playthrough|tutorial|\\bvlog|podcast|\\breview\\b|\\bnews\\b|\\blive ?stream|\\bplays?\\b|\\bep(?:isode)?\\.? ?\\d|"
        + "實況|实况|直播|攻略|教學|教学|解說|解说|開箱|开箱|新聞|新闻|訪談|访谈|預告|预告|第 ?[0-9一二三四五六七八九十]+ ?[集話话]|配信|切り抜き|解説|ニュース|방송|뉴스|강의", Pattern.CASE_INSENSITIVE);
    /** What this title of a web page sounds like: 1 music, -1 somebody talks, plays or explains something, 0 no idea. */
    static int tone(String title) { return title == null ? 0 : titled(title) ? 1 : TALKED.matcher(title).find() ? -1 : 0; }

    /** Is there a page with music to be seen (1), or one where somebody talks (-1)? Only when they may read titles at all. */
    private static int tone() {
        if (!NeuroCfg.on("DesktopPeek")) return 0;
        int r = 0;
        for (String t : Desktop.visibleTitlesRaw()) if (!Desktop.blacklisted(t)) { int k = tone(t); if (k > 0) return 1; if (k < 0) r = -1; }
        return r;
    }

    // ------------------------------------------------------------ the beat

    /** {@code at}: the time (seconds) of one of its beats; {@code sure}: 0..1, how much of the ups and downs of the loudness goes along with it. */
    static final class Beat {
        final double bpm, at, sure;
        Beat(double bpm, double at, double sure) { this.bpm = bpm; this.at = at; this.sure = sure; }
        @Override public String toString() { return String.format(Locale.ROOT, "%.1f bpm, sure %.2f", bpm, sure); }
    }

    /** From here on it is a beat. Tried with 45 pieces of music and 20 minutes of speech (test/MusicTry): speech stays below 0.19, music that one can dance to is mostly between 0.3 and 0.8. */
    static final double SURE = 0.22;
    private static final double GRID = 1 / 60.0;

    /** The beat in the first n values of loudness v (0..1) at the times t (seconds, rising). Null: too short, or silent. */
    static Beat beat(double[] t, float[] v, int n) {
        if (n < 60) return null;
        int m = (int) ((t[n - 1] - t[0]) / GRID) + 1;
        if (m < 240) return null;
        double[] x = new double[m];
        Arrays.fill(x, -1);
        for (int i = 0; i < n; i++) { int k = Math.min(m - 1, (int) ((t[i] - t[0]) / GRID)); x[k] = Math.max(x[k], v[i]); }
        double top = 0;
        for (int i = 0; i < m; i++) { if (x[i] < 0) x[i] = i == 0 ? 0 : x[i - 1]; top = Math.max(top, x[i]); }      // no number in this moment: like the one before
        if (top < 0.002) return null;
        for (int i = 0; i < m; i++) x[i] = 20 * Math.log10(Math.max(x[i], top * 0.01));                              // in decibels, 40 below the loudest at most
        double[] o = new double[m];                                                                                 // how much louder it has become
        for (int i = 3; i < m; i++) o[i] = Math.min(12, Math.max(0, x[i] - (x[i - 1] + x[i - 2] + x[i - 3]) / 3));
        double[] s = new double[m];
        for (int i = 0; i < m; i++) s[i] = (o[Math.max(0, i - 1)] + 2 * o[i] + o[Math.min(m - 1, i + 1)]) / 4;
        double[] a = new double[m];
        int w = 30;                                                                                                 // compared with half a second before and after
        double sum = 0; int cnt = 0;
        for (int i = 0; i < Math.min(m, w); i++) { sum += s[i]; cnt++; }
        for (int i = 0; i < m; i++) {
            if (i + w < m) { sum += s[i + w]; cnt++; }
            if (i - w - 1 >= 0) { sum -= s[i - w - 1]; cnt--; }
            a[i] = s[i] - sum / cnt;
        }
        int L = Math.min(m * 2 / 3, (int) (3.2 / GRID));
        double[] r = new double[L + 2];                                                                             // how much it is like itself so much later
        double zero = 1e-9;
        for (int i = 0; i < m; i++) zero += a[i] * a[i];
        for (int l = 1; l < r.length; l++) { double q = 0; for (int i = 0; i + l < m; i++) q += a[i] * a[i + l]; r[l] = q / zero * m / (m - l); }
        double best = -9, bestT = 0;
        for (double T = 60 / 152.0; T <= 60 / 75.0; T += 0.0015) {                                                  // a faster song: they take every second beat
            double q = 0, ws = 0, low = 9;
            for (int k = 1; k <= 4; k++) { if (k * T / GRID >= L) break; double g = k == 1 || k == 2 ? 1 : 0.7, z = near(r, k * T / GRID); q += g * z; ws += g; low = Math.min(low, z); }
            q = 0.5 * q / ws + 0.5 * low;                                                                           // all of them: with half as many again, only every second one fits
            double far = Math.log(60 / T / 118) / Math.log(2);
            q *= Math.exp(-0.5 * far * far / (0.7 * 0.7));
            if (q > best) { best = q; bestT = T; }
        }
        double T = bestT;
        for (int k = 2; k <= 8; k++) {                                                                              // over several beats the length can be told more exactly
            double c = k * T / GRID;
            if (c + 3 >= L) break;
            int p = (int) Math.round(c);
            for (int j = (int) Math.round(c) - 2; j <= c + 2; j++) if (r[j] > r[p]) p = j;
            if (p < 1 || p + 1 >= r.length || r[p] < r[p - 1] || r[p] < r[p + 1]) continue;                          // no top of a hill: its slope would lead anywhere
            double d = r[p - 1] - 2 * r[p] + r[p + 1], sh = d < 0 ? Math.max(-0.5, Math.min(0.5, 0.5 * (r[p - 1] - r[p + 1]) / d)) : 0;
            if (r[p] > 0.6 * best) T = (p + sh) * GRID / k;
        }
        double q = 0; int c = 0;
        for (int k = 1; k <= 4; k++) if (k * T / GRID < L) { q += near(r, k * T / GRID); c++; }
        double sure = c == 0 ? 0 : Math.max(0, Math.min(1, q / c));
        double bestP = -1e9, at = 0;                                                                                // where they fall
        for (double f = 0; f < T; f += 0.004) {
            double z = 0; int y = 0;
            for (double e = f; e < (m - 1) * GRID; e += T) { double g = e / GRID; int i = (int) g; z += s[i] * (1 - g + i) + s[Math.min(m - 1, i + 1)] * (g - i); y++; }
            if (y > 0 && z / y > bestP) { bestP = z / y; at = f; }
        }
        return new Beat(60 / T, t[0] + at + GRID / 2, sure);
    }

    private static double near(double[] r, double at) {
        int i = (int) at;
        if (i < 1 || i + 1 >= r.length) return 0;
        double f = at - i;
        return Math.max(r[i] * (1 - f) + r[i + 1] * f, 0.9 * Math.max(r[i], r[i + 1]));
    }

    // ------------------------------------------------------------ music, or somebody who talks?

    /** What the loudness of the last seconds tells: {how sure the beat is, its speed, how much of the time it is far below the loudest, how much it goes up and down (dB)}. Null: too short, or silent. */
    static double[] marks(double[] t, float[] v, int n) {
        Beat b = beat(t, v, n);
        if (b == null) return null;
        int m = (int) ((t[n - 1] - t[0]) / 0.08) + 1;
        double[] x = new double[m];
        for (int i = 0; i < n; i++) { int k = (int) ((t[i] - t[0]) / 0.08); x[k] = Math.max(x[k], v[i]); }
        for (int k = 1; k < m; k++) if (x[k] == 0) x[k] = x[k - 1];
        double[] q = x.clone(); Arrays.sort(q);
        double top = Math.max(1e-4, q[(int) (0.95 * (m - 1))]), far = 0, avg = 0, var = 0;
        for (int k = 0; k < m; k++) { if (x[k] < top * 0.316) far++; double d = 20 * Math.log10(Math.max(x[k], top * 0.03)); avg += d; var += d * d; }
        return new double[]{b.sure, b.bpm, far / m, Math.sqrt(Math.max(0, var / m - avg / m * avg / m))};
    }

    /** How often it is looked whether it is music. */
    static final double LOOK = 1.5;
    /**
     * Collects from look to look what speaks for music. Who talks makes a pause after every word; a song has none, and its beat has the same speed all the time.
     * The weights are learned from 17 songs and 21 records against 80 pieces of talk, films with music behind, games and noise (_t/music/fit.py).
     */
    static final class Judge {
        private final double[] speeds = new double[6]; private int seen = 0;
        double sum = 0;
        /** {@code tone}: what the title of the page says, 1 music, -1 somebody plays or explains something, 0 nothing. {@code music}: it was music until now. */
        boolean look(double[] q, int tone, boolean music) {
            if (q == null) { sum = Math.min(sum, 0); return music; }
            double same = 0; int c = 0;
            for (int back = 3; back <= 6 && back <= seen; back++) {                                                 // not the last ones: they have heard mostly the same seconds
                double f = q[1] / speeds[(seen - back) % 6]; c++;
                for (double k : new double[]{0.5, 1, 2}) if (Math.abs(f * k - 1) < 0.025) { same++; break; }
            }
            speeds[seen++ % 6] = q[1];
            double x = -0.2 + 3.78 * Math.min(q[0], 0.6) - 4.24 * Math.min(q[2], 0.7) - 0.23 * Math.min(q[3], 14) + 1.23 * (c == 0 ? 0.3 : same / c);
            sum = Math.max(music ? -4 : -2, Math.min(5, sum + x + (tone > 0 ? 1.2 : tone < 0 ? -0.5 : 0)));
            return sum > (music ? -2.5 : tone > 0 ? 0.8 : 2.2);
        }
    }

    // ------------------------------------------------------------ the clock they dance to

    static double seconds() { return System.nanoTime() / 1e9; }
    /** One beat is so long, and one of them was then; {@code slip}: what is left of the last correction, it fades within a second so that nobody jumps. */
    private static double length = 0.5, zero = seconds(), slip = 0, slipAt = 0;

    /** How many beats have passed, with parts. Without music it is 120 a minute. */
    public static double beats() { double s = Songs.beats(0); return Double.isNaN(s) ? own() : s; }
    private static synchronized double own() { double n = seconds(); return (n - zero) / length + slip * Math.exp(-(n - slipAt) / 0.35); }
    /** A song they have sung themselves is over: the clock goes on from there. */
    static synchronized void goOn(double beats, double beat) { length = Math.max(0.3, Math.min(1, beat)); zero = seconds() - beats * length; slip = 0; }
    static synchronized double bpm() { return 60 / length; }
    /** The same at the moment when a picture that is chosen now is seen: it stays for a step, and it is drawn one step late (see Smooth). */
    public static double ahead() { double s = Songs.beats(0.07); if (!Double.isNaN(s)) return s; synchronized (Music.class) { return own() + 0.07 / length; } }

    /** Another beat was found: the clock goes over to it, and keeps counting. {@code jump}: nobody dances yet. */
    static synchronized void follow(Beat b, boolean jump) {
        double n = seconds(), was = beats(), T = 60 / b.bpm, now = (n - b.at) / T;
        if (!jump && Math.abs(T / length - 1) > 0.08) return;                                                       // half as fast all of a sudden? The feet do not follow that
        double off = now - was;
        now -= jump ? 0 : Math.round(off);
        if (jump) now += 2 * Math.round((was - now) / 2);                                                           // left stays left
        else if (Math.abs(now - was) > 0.3) return;                                                                 // between the beats: more likely an error
        length = T;
        zero = n - now * T;
        slip = jump ? 0 : was - now;
        slipAt = n;
    }

    // ------------------------------------------------------------ listening

    /** What can be heard. */
    interface Ear {
        /** The program that is the loudest just now, not one of us; null: silence. */
        String who();
        /** How loud is that program at this moment (0..1)? Below 0: it is not there any more. */
        float level();
        /** Is it the program in front (a game that is being played, a film)? */
        boolean front();
    }
    /** Test hook: replaces Windows. */
    static volatile Ear mockEar = null;
    /** Test hook: everything goes so much faster (waiting times). */
    static volatile double hurry = 1;

    private static final double[] T = new double[1200];
    private static final float[] V = new float[1200];
    private static int filled = 0;

    /** Notes down how loud it is for so long. False: it has become silent. */
    private static boolean listen(Ear e, double seconds) throws InterruptedException {
        double end = seconds() + seconds, loud = seconds();
        while (seconds() < end) {
            float v = e.level();
            double n = seconds();
            if (filled == T.length) { int drop = T.length / 4; System.arraycopy(T, drop, T, 0, filled - drop); System.arraycopy(V, drop, V, 0, filled - drop); filled -= drop; }
            if (filled > 0 && n - T[filled - 1] > 0.5) filled = 0;                                                  // a gap: what was before does not count
            T[filled] = n; V[filled++] = Math.max(0, v);
            if (v > SILENT) loud = n;
            if (v < 0 || n - loud > 1.3) return false;
            Thread.sleep(10);
        }
        return true;
    }
    static final float SILENT = 0.003f;

    /** The beat of the last seconds. */
    private static Beat beat(double seconds) {
        int from = 0;
        while (from < filled && T[filled - 1] - T[from] > seconds) from++;
        return beat(Arrays.copyOfRange(T, from, filled), Arrays.copyOfRange(V, from, filled), filled - from);
    }

    /** Is there music right now (for 「你在聽什麼」 and tests)? */
    static volatile boolean playing = false;
    static volatile String source = null;
    static volatile Beat last = null;

    static synchronized void start() {
        if (thread != null || !Desktop.WIN) return;
        thread = new Thread(Music::run, "NeuroMusic");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }
    private static Thread thread = null;

    private static boolean wanted() { return NeuroCfg.on("MusicDance") && !Focus.on() && !Brain.busy() && !Songs.on() && !Desktop.locked(); }

    private static void pause(double seconds) throws InterruptedException { Thread.sleep(Math.max(5, (long) (seconds * 1000 / hurry))); }

    private static void run() {
        Windows real = null;
        while (true) {
            try {
                if (!wanted()) { playing = false; source = null; if (real != null) { real.close(); real = null; } pause(3); continue; }
                Ear e = mockEar;
                if (e == null) e = real != null ? real : (real = new Windows());
                String who = e.who();
                if (who == null || kind(who) == NO) { pause(2); continue; }
                song(e, who);
            } catch (InterruptedException e) { return; }
            catch (Throwable t) {
                log.log(Level.FINE, "music", t);
                if (real != null) { real.close(); real = null; }
                try { Thread.sleep(30000); } catch (InterruptedException e) { return; }                              // no sound card, or no longer
            }
        }
    }

    /** The last eight seconds, as the judge wants them. */
    private static double[] heard() {
        int from = 0;
        while (from < filled && T[filled - 1] - T[from] > 8) from++;
        return marks(Arrays.copyOfRange(T, from, filled), Arrays.copyOfRange(V, from, filled), filled - from);
    }

    /** This program is playing something: is it music? As long as it is, they dance to it now and then. Comes back when it has stopped. */
    private static void song(Ear e, String who) throws InterruptedException {
        int kind = kind(who), tone = kind == BROWSER ? tone() : 0, tries = 0;
        double began = seconds(), next = 0, asked = began, checked = began;
        Judge judge = new Judge();
        boolean music = false, said = false;
        filled = 0;
        while (wanted()) {
            if (seconds() - checked > 2 / hurry || filled == 0) {                                                   // still the same program?
                checked = seconds();
                String now = e.who();
                if (now == null) { pause(1); now = e.who(); if (now == null) pause(2); if (now == null) now = e.who(); }      // between two songs
                if (now == null || !now.equals(who)) break;
            }
            if (kind == OTHER && !music && e.front() && !player(who)) { pause(1.5); judge = new Judge(); continue; }      // a game that is being played
            boolean sound = listen(e, LOOK);
            if (kind == BROWSER && (seconds() - asked) * hurry > 5) { asked = seconds(); int was = tone; tone = tone(); if (tone != was && !music) judge.sum = Math.min(judge.sum, 0); }
            boolean yes = kind == PLAYER ? (seconds() - began) * hurry >= 2.5 : judge.look(sound && filled > 0 && T[filled - 1] - T[0] >= 3.9 ? heard() : null, tone, music);
            if (!sound) { checked = 0; if (music && Brain.dancing()) Brain.stopDancing(); if (filled > 0 && e.level() < 0) filled = 0; continue; }
            if (yes && !music) {
                next = seconds() + Math.random() / hurry;
                log.info("music: " + who + (kind == PLAYER ? "" : String.format(Locale.ROOT, ", after %.0f s", seconds() - began)));
            } else if (!yes && music) { log.info("no music any more: " + who); Brain.stopDancing(); judge = new Judge(); }
            music = playing = yes;
            source = yes ? who : null;
            if (!music) { if (++tries > 40 && judge.sum < -2) { tries = 34; pause(6); filled = 0; } continue; }      // a long film: not all the time
            if (Brain.dancing()) {
                Beat b = beat(8);
                if (b != null && b.sure >= SURE) { last = b; follow(b, false); }
                continue;
            }
            if (seconds() < next || T[filled - 1] - T[0] < 5) continue;
            Beat b = last = beat(8);                                                                                // where is the beat?
            if (b != null && b.sure >= 0.12) follow(b, true);
            int beats = 24 + 8 * (int) (Math.random() * 4);
            if (Brain.dance(!said || Math.random() < 0.4, beats) > 0) { said = true; next = seconds() + beats * length + (kind == PLAYER || tone > 0 ? 18 + 35 * Math.random() : 30 + 50 * Math.random()) / hurry; } else next = seconds() + 6 / hurry;
        }
        playing = false;
        source = null;
        Brain.stopDancing();
    }

    /** Programs that show films: with them it may be in front. */
    private static final Set<String> FILMS = set("vlc,mpv,mpc-hc,mpc-hc64,mpc-be,mpc-be64,potplayer,potplayermini,potplayermini64,kmplayer,gom,video.ui,msedgewebview2");
    private static boolean player(String who) { return FILMS.contains(who); }

    // ------------------------------------------------------------ Windows

    /** One object of Windows: its functions have numbers. */
    private static final class Com {
        final Pointer p;
        Com(Pointer p) { this.p = p; }
        Function function(int number) { return Function.getFunction(p.getPointer(0).getPointer((long) number * Native.POINTER_SIZE), Function.ALT_CONVENTION); }
        int call(int number, Object... args) {
            Object[] a = new Object[args.length + 1];
            a[0] = p;
            System.arraycopy(args, 0, a, 1, args.length);
            return function(number).invokeInt(a);
        }
        /** The object this function hands out, or null. */
        Com get(int number, Object... args) {
            PointerByReference r = new PointerByReference();
            Object[] a = Arrays.copyOf(args, args.length + 1);
            a[args.length] = r;
            return call(number, a) == 0 && r.getValue() != null ? new Com(r.getValue()) : null;
        }
        Com as(Guid.GUID.ByReference id) { return get(0, id); }
        void free() { call(2); }
    }
    private static Guid.GUID.ByReference id(String s) { return new Guid.GUID.ByReference(new Guid.GUID("{" + s + "}")); }

    /** One program that makes sound. */
    private static final class Voice { String name; int pid; Com meter; float loud; }

    static final class Windows implements Ear {
        private static final Guid.GUID.ByReference ENUMERATOR = id("BCDE0395-E52F-467C-8E3D-C4579291692E"), I_ENUMERATOR = id("A95664D2-9614-4F35-A746-DE8DB63617E6"),
            I_METER = id("C02216F6-8C67-4B5B-9D00-D008E73E0064"), I_SESSIONS = id("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), I_CONTROL = id("BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D"), I_VOLUME = id("5CDF2C82-841E-4546-9722-0CF74078229A");
        private final int me = Kernel32.INSTANCE.GetCurrentProcessId();
        private final Memory number = new Memory(8);
        private Com devices, device, all, volume;
        private double deviceAt = -99;
        private Voice loudest;
        private Function peak;                                                                                      // of the loudest, ready to be asked often
        private Object[] peakArgs;

        Windows() {
            Ole32.INSTANCE.CoInitializeEx(null, 0);                                                                 // also when it was done before: that does no harm
            PointerByReference r = new PointerByReference();
            int h = Ole32.INSTANCE.CoCreateInstance(ENUMERATOR, null, 23, I_ENUMERATOR, r).intValue();
            if (h != 0 || r.getValue() == null) throw new IllegalStateException("no list of sound devices: " + Integer.toHexString(h));
            devices = new Com(r.getValue());
        }

        /** The device one hears now (somebody may have plugged in headphones). */
        private boolean device() {
            if (device != null && seconds() - deviceAt < 10) return true;
            free();
            device = devices.get(4, 0, 1);
            if (device == null) return false;                                                                       // there is none
            all = device.get(3, I_METER, 23, null);
            volume = device.get(3, I_VOLUME, 23, null);
            deviceAt = seconds();
            return all != null;
        }
        private void free() {
            quiet();
            for (Com c : new Com[]{all, volume, device}) if (c != null) c.free();
            all = volume = device = null;
        }
        private void quiet() { if (loudest != null) loudest.meter.free(); loudest = null; peak = null; }

        private float peak(Com meter) { return meter.call(3, number) == 0 ? number.getFloat(0) : -1; }

        /** A loudness is that of one hundredth of a second: a few of them. */
        private float peak(Com meter, int times) throws InterruptedException {
            float v = 0;
            for (int i = 0; i < times; i++) { if (i > 0) Thread.sleep(20); v = Math.max(v, peak(meter)); }
            return v;
        }

        @Override public String who() {
            try {
                if (!device()) return null;
                if (peak(all, 3) <= SILENT || volume != null && volume.call(15, number) == 0 && number.getInt(0) != 0) { quiet(); return null; }      // silent, or switched to mute
                List<Voice> l = voices();
                for (int i = 0; i < 4; i++) { if (i > 0) Thread.sleep(25); for (Voice v : l) v.loud = Math.max(v.loud, peak(v.meter)); }
                Voice b = null;
                for (Voice v : l) if (v.loud > SILENT && (b == null || v.loud > b.loud)) b = v;
                for (Voice v : l) if (v != b) v.meter.free();
                quiet();
                loudest = b;
                if (b == null) return null;
                peak = b.meter.function(3);
                peakArgs = new Object[]{b.meter.p, number};
                return b.name;
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); return null; }
        }

        @Override public float level() { return peak == null ? -1 : peak.invokeInt(peakArgs) == 0 ? number.getFloat(0) : -1; }

        /** All programs that have the sound open just now, but not us. */
        private List<Voice> voices() {
            List<Voice> out = new ArrayList<Voice>();
            Com m = device.get(3, I_SESSIONS, 23, null);
            if (m == null) return out;
            Com l = m.get(5);
            if (l != null) {
                int n = l.call(3, number) == 0 ? number.getInt(0) : 0;
                for (int i = 0; i < n; i++) {
                    Com s = l.get(4, i);
                    if (s == null) continue;
                    if (s.call(3, number) == 0 && number.getInt(0) == 1) {                                          // it is playing
                        Com c = s.as(I_CONTROL), meter = null;
                        if (c != null) {
                            int h = c.call(14, number), pid = number.getInt(0);
                            if (h >= 0 && pid != 0 && pid != me && c.call(15) != 0) meter = s.as(I_METER);           // not the sounds of Windows itself
                            if (meter != null) { Voice v = new Voice(); v.pid = pid; v.name = name(pid); v.meter = meter; out.add(v); }
                            c.free();
                        }
                    }
                    s.free();
                }
                l.free();
            }
            m.free();
            return out;
        }

        /** The file name of a program, without .exe and in small letters; "" when Windows does not tell. */
        private static String name(int pid) {
            WinNT.HANDLE h = Kernel32.INSTANCE.OpenProcess(0x1000, false, pid);                                     // PROCESS_QUERY_LIMITED_INFORMATION
            if (h == null) return "";
            try {
                char[] b = new char[1024];
                IntByReference n = new IntByReference(b.length);
                if (!Kernel32.INSTANCE.QueryFullProcessImageName(h, 0, b, n)) return "";
                String s = new String(b, 0, n.getValue());
                s = s.substring(s.lastIndexOf('\\') + 1).toLowerCase(Locale.ROOT);
                return s.endsWith(".exe") ? s.substring(0, s.length() - 4) : s;
            } finally { Kernel32.INSTANCE.CloseHandle(h); }
        }

        @Override public boolean front() {
            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(User32.INSTANCE.GetForegroundWindow(), pid);
            return loudest != null && (pid.getValue() == loudest.pid || name(pid.getValue()).equals(loudest.name));
        }

        void close() {
            try { free(); if (devices != null) devices.free(); devices = null; Ole32.INSTANCE.CoUninitialize(); } catch (Throwable t) { log.log(Level.FINE, "close", t); }
        }
    }

    /** For looking at it by hand: which programs are playing, how loud. */
    static String look() {
        Windows w = new Windows();
        try {
            if (!w.device()) return "no device";
            StringBuilder b = new StringBuilder("all " + w.peak(w.all, 5));
            for (Voice v : w.voices()) { b.append(" | ").append(v.name).append(' ').append(w.peak(v.meter, 5)).append(" kind ").append(kind(v.name)); v.meter.free(); }
            return b.toString();
        } catch (InterruptedException e) { return "stopped"; }
        finally { w.close(); }
    }
}
