package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** Which songs the user asks for most. Only what he chose himself and heard (nearly) to the end counts. Kept in conf/songcounts.tsv; now and then one of them offers to sing one of these again. */
final class Favourites {
    private Favourites() {}
    private static final Logger log = Logger.getLogger(Favourites.class.getName());
    /** Test hook. */
    static File file = new File("./conf/songcounts.tsv");
    /** So often before it is offered; so many of them before there is a list; so long between two offers, and after the song was sung. */
    static final int OFTEN = 3, ENOUGH = 3, LIST = 20;
    static long GAP_MS = 3 * 3600000L, RESTED_MS = 2 * 3600000L, ANSWER_MS = 120000;

    static final class Count { final Playlist.Item item; double n; long last; Count(Playlist.Item i) { item = i; } }
    private static List<Count> all = null;
    /** The file the user has asked for, until it is over. */
    private static volatile String chosen = null;
    private static volatile Playlist.Item offered = null;
    private static volatile long offeredAt = 0;
    private static volatile Toast card = null;
    private static final long begun = System.currentTimeMillis();

    private static void load() {
        if (all != null) return;
        all = new ArrayList<Count>();
        if (!file.isFile()) return;
        try {
            for (String x : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                String[] p = x.split("\t", 3);
                if (x.startsWith("#") || p.length < 3) continue;
                Playlist.Item i = Playlist.Item.read(p[2].split("\t", -1));
                if (i == null) continue;
                Count c = new Count(i);
                try { c.n = Double.parseDouble(p[0]); c.last = Long.parseLong(p[1]); } catch (NumberFormatException e) { continue; }
                all.add(c);
            }
        } catch (Exception e) { log.log(Level.WARNING, "song counts", e); }
    }
    private static void save() {
        StringBuilder b = new StringBuilder("# how often you asked for which song (only on this PC); written by the pet, can be deleted\n");
        for (Count c : all) b.append(c.n).append('\t').append(c.last).append('\t').append(c.item.line()).append('\n');
        try {
            File n = new File(file.getPath() + ".new");
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            Files.write(n.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(n.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { log.log(Level.WARNING, "song counts", e); }
    }
    /** Test hook. */
    static synchronized void again() { all = null; chosen = null; offered = null; offeredAt = 0; }

    /** The user picked this one himself. */
    static void chose(Songs.Song s) { chosen = s == null ? null : s.file.getName(); }

    /** It is over; {@code part}: how much of it was sung. */
    static void sung(Songs.Song s, double part) {
        if (s == null || !s.file.getName().equals(chosen)) return;
        chosen = null;
        if (part < 0.6 || !NeuroCfg.on("SongCounts")) return;
        Karaoke.Hit h = Karaoke.from(s.file);
        Playlist.Item i = h != null ? Playlist.Item.of(h) : Playlist.Item.of(s);
        synchronized (Favourites.class) {
            load();
            Count c = null;
            for (Count o : all) if (o.item.same(i) || o.item.title().equals(i.title()) && o.item.who().equals(i.who())) c = o;
            if (c == null) all.add(c = new Count(i));
            long now = System.currentTimeMillis();
            c.n = c.n * worn(now - c.last) + 1; c.last = now;
            save();
        }
    }
    /** What was sung long ago counts less: half of it after two months. */
    private static double worn(long ago) { return Math.pow(0.5, Math.max(0, ago) / (60 * 86400000.0)); }

    /** The most often chosen first. */
    static synchronized List<Playlist.Item> top() {
        load();
        final long now = System.currentTimeMillis();
        List<Count> l = new ArrayList<Count>(all);
        Collections.sort(l, (a, b) -> { int d = Double.compare(b.n * worn(now - b.last), a.n * worn(now - a.last)); return d != 0 ? d : Long.compare(b.last, a.last); });
        List<Playlist.Item> o = new ArrayList<Playlist.Item>();
        for (Count c : l) if (o.size() < LIST && (c.item.song() != null || c.item.hit != null && Karaoke.on())) o.add(c.item);
        return o;
    }
    static boolean enough() { return top().size() >= ENOUGH; }
    static synchronized void forget() { load(); all.clear(); save(); }

    // ------------------------------------------------------------ 「要不要再唱一次？」

    /** Something she could offer to sing now, or null. */
    private static synchronized Playlist.Item idea(String set) {
        load();
        long now = System.currentTimeMillis();
        if (!NeuroCfg.on("SongCounts") || !NeuroCfg.on("SongOffer") || Songs.on() || now - Math.max(begun, offeredAt) < (offeredAt == 0 ? GAP_MS / 9 : GAP_MS)) return null;
        List<Count> l = new ArrayList<Count>();
        for (Count c : all) if (c.n * worn(now - c.last) >= OFTEN - 0.3 && now - c.last > RESTED_MS && c.item.sung(set) && (c.item.song() != null ? Songs.any(c.item.song()) : c.item.hit != null && Karaoke.on())) l.add(c);
        if (l.isEmpty()) return null;
        double sum = 0; for (Count c : l) sum += c.n;
        double r = Brain.rnd.nextDouble() * sum;
        for (Count c : l) if ((r -= c.n) <= 0) return c.item;
        return l.get(0).item;
    }

    /** She offers one of the favourites. False: there is nothing to offer now. */
    static boolean offer(final Mascot m) {
        final String set = Brain.base(m.getImageSet());
        final Playlist.Item i = idea(set);
        String line = i == null ? null : LineLibrary.pick(set, "song.offer");
        if (line == null) return false;
        offered = i; offeredAt = System.currentTimeMillis();
        String said = Lang.fill(set, line, (g, l) -> i.title()), recorded = LineLibrary.pick(set, "song.offer.plain");
        if (LiveVoice.ready()) LiveVoice.prepare(set, said, false, 0, 9000);
        Brain.say(m, said, recorded == null ? said : recorded, false);
        if (!Desktop.foregroundFullscreen()) {
            final Toast t = Toast.card(NeuroUi.face(m), "要聽歌嗎？", i.title(), i.who(), NeuroSettings.ACCENT, new String[]{"唱吧", "不用了"}, k -> { if (k == 0) yes(m); else no(); });
            card = t;
            Brain.later(40000, () -> { if (card == t) card = null; t.shut(); });
        }
        return true;
    }
    static boolean waiting() { return offered != null && System.currentTimeMillis() - offeredAt < ANSWER_MS && !Songs.on(); }
    private static void close() { Toast t = card; card = null; if (t != null) t.shut(); }
    static void no() { offered = null; close(); }
    static void yes(Mascot m) {
        Playlist.Item i = offered;
        offered = null; close();
        if (i != null) Playlist.sing(Collections.singletonList(i), m);
    }

    private static final Pattern YES = Pattern.compile("^(?:好+|要+|想+|嗯+|對|可以|當然|唱吧?|來吧?|行|想聽|要聽|我要聽?|快唱|承認|我承認|yes|yeah|yep|yup|ok|okay|sure|please|sing it|do it|go ahead|はい|うん|聴く|聴きたい|お願い|歌って|いいよ|응|네|좋아|그래|들을래|불러 ?줘)(?:[啊呀吧喔哦啦的唱聽]|please|よ|！)*$", Pattern.CASE_INSENSITIVE),
        NO = Pattern.compile("^(?:不+|不要|不用|不想|不了|先不要|下次|等等|no|nope|nah|not now|later|no thanks|いいえ|いや|いらない|今はいい|아니|싫어|나중에|됐어)(?:[啊呀吧喔哦啦了聽]|用|了)*$", Pattern.CASE_INSENSITIVE),
        MINE = Pattern.compile("最常(?:點|聽|唱)|(?:我|最)(?:的)?最?愛(?:聽|點)?的(?:歌|那)|我的最愛|\\bmy (?:favou?rites?|top songs|most played)\\b|お気に入り|よく(?:聴|選)ぶ?く?曲|(?:자주|제일 좋아하는|즐겨) ?(?:듣는|고르는)? ?노래");
    /** "yes", "no" to her offer; "fav": 「唱我最常點的」; or null. */
    static String wish(String text) {
        if (text == null || text.length() > 60) return null;
        String s = S2T.convert(When.half(text)).toLowerCase(java.util.Locale.ROOT).replaceAll("[!?.,~。！？，～、\\s]+$", "").trim();
        if (waiting()) { if (YES.matcher(s).find()) return "yes"; if (NO.matcher(s).find()) return "no"; }
        return MINE.matcher(s).find() && Playlist.PLAY.matcher(s).find() ? "fav" : null;
    }
    /** Does it. False: not for us. */
    static boolean command(String text, Mascot m) {
        String w = wish(text);
        if (w == null) return false;
        if (w.equals("yes")) yes(m);
        else if (w.equals("no")) { no(); Brain.sayCategory(m, "reply.quiet", true); }
        else { List<Playlist.Item> l = top(); if (l.isEmpty()) Brain.sing(null, null, m); else Playlist.sing(l, m); }
        return true;
    }
}
