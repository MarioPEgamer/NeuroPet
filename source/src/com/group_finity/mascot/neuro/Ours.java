package com.group_finity.mascot.neuro;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The beats and mouths that were made with care for some songs (ours.tsv: numbers only, neither sound nor words). When such a song comes from the site, or somebody puts it there,
 * it is listened to first; if it is the same recording, ours are moved to where it begins and taken instead of what was heard.
 */
final class Ours {
    private Ours() {}
    private static final Logger log = Logger.getLogger(Ours.class.getName());
    static final class One {
        Songs.Song song; String name; double seconds, full, lead; double[] beats; String big, mouth, neuro, evil, him; long bytes;
        /** The length of the song with its voices. */
        double whole() { return full > 0 ? full : seconds; }
    }
    private static List<One> all;

    static synchronized List<One> all() {
        if (all != null) return all;
        List<One> l = new ArrayList<One>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Ours.class.getResourceAsStream("/ours.tsv"), StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) {
                String[] p = s.split("\t", -1);
                if (p.length < 10) continue;
                One o = new One();
                o.name = p[0]; o.song = Songs.named(new File(p[0] + ".mp3"));
                o.seconds = Double.parseDouble(p[1]); o.full = p[2].isEmpty() ? 0 : Double.parseDouble(p[2]); o.lead = p[3].isEmpty() ? 0 : Double.parseDouble(p[3]);
                String[] b = p[4].split(" "); o.beats = new double[b.length]; for (int i = 0; i < b.length; i++) o.beats[i] = Double.parseDouble(b[i]);
                o.big = p[5]; o.mouth = p[6]; o.neuro = p[7]; o.evil = p[8]; o.him = p[9]; o.bytes = p.length < 11 || p[10].isEmpty() ? 0 : Long.parseLong(p[10]);
                l.add(o);
            }
        } catch (Throwable t) { log.log(Level.WARNING, "ours.tsv", t); }
        return all = l;
    }

    /** By the name of the file only: the title, and nobody sings in it who does not in ours. {@code seconds} 0: not known. Null: none of ours. */
    static One of(File song, double seconds) {
        Songs.Song s = Songs.named(song);
        if (Karaoke.otherwise(s.title)) return null;
        for (One o : all()) if (Karaoke.same(o.song.title, s.title) && o.song.who.containsAll(s.who) && (seconds <= 0 || Math.abs(o.whole() - seconds) <= 3)) return o;
        return null;
    }

    private static final int FAR = 150;
    /** How much later this recording is than ours, in seconds; NaN: it is another one. {@code mouth}, {@code beats}: what was heard in it. */
    static double later(One o, String mouth, double[] beats) {
        int n = o.mouth.length(), m = mouth.length(), at = 0; double best = -1;
        for (int k = -FAR; k <= FAR; k++) {
            int a = 0, b = 0, both = 0, all = 0;
            for (int i = Math.max(0, -k); i < n && i + k < m; i++) { boolean x = o.mouth.charAt(i) > '0', y = mouth.charAt(i + k) > '0'; all++; if (x) a++; if (y) b++; if (x && y) both++; }
            if (all < 250 || a == 0 || b == 0 || a == all || b == all) continue;
            double pa = a / (double) all, pb = b / (double) all, c = (both / (double) all - pa * pb) / Math.sqrt(pa * (1 - pa) * pb * (1 - pb));
            if (c > best) { best = c; at = k; }
        }
        double by = at / 25.0;
        double[] d = new double[beats.length];                                                       // the mouths are 40 ms apart; the beats tell it better
        for (int i = 0; i < d.length; i++) { double t = beats[i] - by; int j = Arrays.binarySearch(o.beats, t); if (j < 0) j = -j - 1; double x = j < o.beats.length ? t - o.beats[j] : 9, y = j > 0 ? t - o.beats[j - 1] : 9; d[i] = Math.abs(x) < Math.abs(y) ? x : y; }
        double mid = Score.share(d, 0.5), wide = Score.share(d, 0.9) - Score.share(d, 0.1);
        boolean beat = Math.abs(mid) < 0.1 && wide < 0.08;
        log.info(String.format(Locale.ROOT, "%s: like ours %.2f, %.2f s later, beats %.3f +- %.3f", o.name, best, by, mid, wide));
        return best >= 0.5 ? beat ? by + mid : by : Double.NaN;
    }

    private static String moved(String mouth, double by, double seconds) {
        int k = (int) Math.round(by * 25), n = (int) Math.ceil(seconds * 25); StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(i - k >= 0 && i - k < mouth.length() ? mouth.charAt(i - k) : '0');
        return b.toString();
    }
    /** The .sing for this recording. */
    static String sing(One o, double by, double seconds) {
        StringBuilder b = new StringBuilder("# made by tools_src/songs/score.py, moved to this recording by the pet (Ours.java)\n").append(String.format(Locale.ROOT, "seconds=%.2f\nfull=%.2f\n", seconds, o.whole()));
        if (Math.abs(o.lead + by) >= 0.02) b.append(String.format(Locale.ROOT, "lead=%.3f\n", o.lead + by));                       // the words have the times of the whole song
        b.append("beats=");
        for (int i = 0; i < o.beats.length; i++) b.append(i > 0 ? " " : "").append(String.format(Locale.ROOT, "%.3f", o.beats[i] + by));
        b.append("\nbig=").append(o.big).append("\nmouth=").append(moved(o.mouth, by, seconds)).append('\n');
        if (!o.neuro.isEmpty()) b.append("neuro=").append(moved(o.neuro, by, seconds)).append('\n');
        if (!o.evil.isEmpty()) b.append("evil=").append(moved(o.evil, by, seconds)).append('\n');
        if (!o.him.isEmpty()) b.append("him=").append(moved(o.him, by, seconds)).append('\n');
        return b.toString();
    }

    /** The official instrumentals come in this folder in "songs". They are put among the songs only where there is no such song yet: what somebody has under that name is never touched. */
    static final String STAGE = "instrumentals";
    private static final String[] KINDS = {".mp3", ".wma", ".wav", ".m4a"};
    static void settle(File songs) {
        File[] l = new File(songs, STAGE).listFiles((d, n) -> n.endsWith(".mp3"));
        if (l == null) return;
        Arrays.sort(l); int put = 0, kept = 0;
        for (File f : l) try {
            String n = f.getName().substring(0, f.getName().length() - 4); File beats = new File(f.getParentFile(), n + ".sing"), sing = new File(songs, n + ".sing"), there = null;
            for (String k : KINDS) if (there == null && new File(songs, n + k).isFile()) there = new File(songs, n + k);
            if (there == null) {
                if (beats.isFile()) Files.move(beats.toPath(), sing.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Files.move(f.toPath(), new File(songs, f.getName()).toPath()); put++;                  // (without REPLACE: it can not replace anything)
                continue;
            }
            if (there.length() != f.length()) { kept++; fit(there, sing); }
            Files.deleteIfExists(beats.toPath()); Files.deleteIfExists(f.toPath());
        } catch (Throwable t) { log.log(Level.WARNING, "instrumental " + f.getName(), t); }
        new File(songs, STAGE).delete();                                                              // only when it is empty
        log.info("instrumentals: " + put + " put there, " + kept + " songs of the user kept");
    }
    /** The song of the user gets our mouth, moved to it; not when it has that already, or somebody has made another one by hand. */
    private static void fit(File song, File sing) throws java.io.IOException {
        One o = of(song, 0);
        String first = sing.isFile() ? new String(Files.readAllBytes(sing.toPath()), StandardCharsets.UTF_8).split("\n", 2)[0] : "";
        boolean stock = first.startsWith("# made by tools_src/songs/score.py"), itself = first.startsWith("# made by the pet itself");
        if (o == null || first.contains("Ours.java") || stock && song.length() == o.bytes || !first.isEmpty() && !stock && !itself) return;
        Score.write(song, 0, Songs.named(song).turtle());                                              // writes only when it has worked
    }
    static void settle() { Thread t = new Thread(() -> settle(Songs.dir), "NeuroInstrumentals"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start(); }

    /** The words of ours, when they lie in the folder (beside the instrumental, say), with their translations; never over words that are there already. True: the song has words now. */
    static boolean words(File song, One o) {
        String to = song.getPath().substring(0, song.getPath().lastIndexOf('.')), from = new File(song.getParentFile(), o.name).getPath();
        if (new File(to + ".lrc").isFile()) return true;
        if (to.equals(from) || !new File(from + ".lrc").isFile()) return false;
        try {
            Files.copy(new File(from + ".lrc").toPath(), new File(to + ".lrc").toPath());
            for (String x : Lang.ALL) { File f = new File(from + "." + x + ".lrc"), g = new File(to + "." + x + ".lrc"); if (f.isFile() && !g.exists()) Files.copy(f.toPath(), g.toPath()); }
            return true;
        } catch (Exception e) { log.log(Level.INFO, "words of ours", e); return false; }
    }
}
