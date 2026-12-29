package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Now and then they begin to sing by themselves (setting "SingAlone", off at first): one of the songs that are on this PC already, of all or of one list. */
final class Whim {
    private Whim() {}
    private static long next = 0;
    private static final ArrayDeque<String> lately = new ArrayDeque<String>();
    private static volatile Songs.Song mine = null;

    /** Did they begin with this one by themselves? Then nobody is asked whether another one should follow. */
    static boolean mine(Songs.Song s) { return s != null && s == mine; }

    private static long gap(double from, double to) { return (long) (Math.max(1, NeuroCfg.d("SingAloneMinutes")) * 60000 * (from + Brain.rnd.nextDouble() * (to - from))); }
    static void again() { next = 0; lately.clear(); mine = null; }

    static void tick(long now) {
        if (!NeuroCfg.on("SingAlone")) { next = 0; return; }
        if (next == 0) { next = now + gap(0.4, 1); return; }
        if (Songs.on()) { next = Math.max(next, now + gap(0.5, 1)); return; }                       // just sung: not again at once
        if (now < next || !may()) return;
        next = now + gap(0.7, 1.3);
        sing();
    }
    /** Only when it does not disturb, and when somebody is there to hear it. */
    private static boolean may() {
        long idle = Desktop.idleMillis();
        return !NewYear.close() && !Brain.quiet() && !Hush.silent() && !Focus.on() && !Brain.gameMode() && !Brain.busy() && !Brain.floorTaken() && !Desktop.foregroundFullscreen() && !Desktop.locked()
            && !Music.playing && !Playlist.going() && !Bank.asking() && idle < 10 * 60000L;
    }
    static List<Songs.Song> from(String which) {
        List<Songs.Song> l = new ArrayList<Songs.Song>();
        if (which.startsWith("list:") || which.equals("fav")) { for (Playlist.Item i : which.equals("fav") ? Favourites.top() : Playlist.songs(which.substring(5))) if (i.song() != null) l.add(i.song()); }
        else l.addAll(Songs.all());
        for (java.util.Iterator<Songs.Song> i = l.iterator(); i.hasNext(); ) if (!Songs.any(i.next())) i.remove();
        return l;
    }
    static boolean sing() {
        List<Songs.Song> l = from(NeuroCfg.get("SingAloneFrom"));
        List<Mascot> who = new ArrayList<Mascot>();
        for (Mascot m : Brain.mascots()) if (!"Tuteling".equals(Brain.base(m.getImageSet())) && !Clones.isClone(m) && !m.isDragging() && !Bed.asleep(m)) who.add(m);
        if (l.isEmpty() || who.isEmpty()) return false;
        List<Songs.Song> fresh = new ArrayList<Songs.Song>(l);
        synchronized (lately) { for (String t : lately) if (fresh.size() > 1) fresh.removeIf(s -> s.title.equals(t)); }
        if (fresh.isEmpty()) fresh = l;
        Songs.Song s = fresh.get(Brain.rnd.nextInt(fresh.size()));
        synchronized (lately) { lately.addLast(s.title); while (lately.size() > 8) lately.removeFirst(); }
        mine = s;
        Brain.sing(s, who.get(Brain.rnd.nextInt(who.size())), (String) null);
        return true;
    }
}
