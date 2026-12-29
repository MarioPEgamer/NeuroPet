package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.util.List;
import java.util.regex.Pattern;

/** 「安可！」: for a while after a song (and also while it is sung) one more can be asked for, by a small card or by word. */
final class Encore {
    private Encore() {}
    static final long OPEN_MS = 5 * 60000L, CARD_MS = 11000;
    static final int LAST = 3;
    private static volatile long over = 0;
    private static volatile int count = 0;
    private static volatile String set = null;
    private static volatile Songs.Song last = null;
    /** Asked for while the song goes on: when it is over. */
    private static volatile boolean next = false;
    private static volatile Toast card = null;
    /** Test hook: what was done. */
    static volatile java.util.function.Consumer<String> told = null;
    private static void tell(String s) { java.util.function.Consumer<String> c = told; if (c != null) c.accept(s); }

    /** A song is over. {@code through}: sung to its end. True: another one follows, nothing more need be said. */
    static boolean over(boolean through, List<Mascot> cast, Songs.Song song) {
        last = song;
        if (cast.isEmpty()) return false;
        long now = System.currentTimeMillis();
        if (now - over > OPEN_MS * 2) count = 0;
        over = now;
        set = Brain.base(cast.get(0).getImageSet());
        final Mascot m = cast.get(0);
        if (!through) { next = false; return false; }
        if (next) { next = false; Brain.later(1200, () -> more(m)); return true; }
        if (!NeuroCfg.on("SongEncore") || Whim.mine(song) || Playlist.more() || Desktop.foregroundFullscreen()) return false;
        tell("card");
        final Toast t = Toast.card(NeuroUi.face(m), "唱完了", Lang.t("還想再聽一首嗎？"), null, NeuroSettings.ACCENT, new String[]{"安可！", "不用了"}, k -> { close(); if (k == 0) more(m); });
        card = t;
        Brain.later(CARD_MS, () -> { if (card == t) card = null; t.shut(); });
        return false;
    }
    /** Another song begins, or it is enough. */
    static void close() { Toast t = card; card = null; if (t != null) t.shut(); }

    /** 「再唱一遍」: the same one. */
    static void again(Mascot near) { Songs.Song s = Songs.on() ? null : last; if (s == null) more(near); else { close(); Favourites.chose(s); Brain.sing(s, near, "encore.yes"); } }

    static void more(Mascot near) {
        close();
        if (Songs.on()) { next = true; tell("later"); return; }
        if (System.currentTimeMillis() - over > OPEN_MS) count = 0;
        Mascot m = set == null ? near : Brain.first(set);
        if (m == null) m = near;
        String s = m == null ? null : Brain.base(m.getImageSet());
        Songs.Song song = Songs.any(s);
        if (song == null) song = Songs.any((String) null);
        String line = ++count >= LAST && !"Tuteling".equals(s) ? "encore.last" : "encore.yes";
        if (count >= LAST) count = 0;
        tell(line);
        Brain.sing(song, m, line);
    }

    private static final Pattern WORD = Pattern.compile("安可|^\\s*(?:拍手|鼓掌|(?:請|幫我)?(?:再|多)(?:唱|來)[一1]?(?:首|曲)(?:歌)?|再來[一1]?首)[吧啊呀啦嘛喔好嗎！!。~～\\s？?]*$|\\bencore\\b|\\bone more (?:song|time)\\b|\\bsing (?:another|one more)\\b|アンコール|もう(?:一|1)(?:曲|回歌)|앙코르|앵콜|한 ?곡 ?더", Pattern.CASE_INSENSITIVE);
    private static final Pattern AGAIN = Pattern.compile("^\\s*(?:請|幫我)?(?:(?:這首|剛剛那首|剛才那首)(?:歌)?)?再唱(?:[一1]?(?:次|遍)|(?:剛剛|剛才)?(?:這|那)首)|\\bsing (?:it|that|this)(?: one| song)? again\\b|もう(?:一|1)(?:回|度)歌|다시 ?(?:한 ?번 ?)?불러", Pattern.CASE_INSENSITIVE);
    static boolean same(String text) { return text != null && text.length() < 40 && last != null && AGAIN.matcher(S2T.convert(text)).find(); }
    static boolean wish(String text) { return text != null && text.length() < 40 && WORD.matcher(S2T.convert(text)).find(); }
}
