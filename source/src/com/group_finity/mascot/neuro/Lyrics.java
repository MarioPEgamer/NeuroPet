package com.group_finity.mascot.neuro;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words of a song with their times: 「name.lrc」 beside 「name.mp3」, the usual kind of file ([01:23.45]words). The translation is in 「name.zh-TW.lrc」 (or .en, .ja, .ko, .zh-CN),
 * or in the same file as a second line with the same time. An empty line takes the words away.
 * A line that is all in brackets is sung by the voices behind, at the same time as the words before it: those stay, it comes along with them.
 */
final class Lyrics {
    private static final Logger log = Logger.getLogger(Lyrics.class.getName());
    private static final Pattern TIME = Pattern.compile("\\[(\\d+):(\\d+(?:[.:]\\d+)?)\\]"), OFFSET = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\s*\\]", Pattern.CASE_INSENSITIVE);

    static final class Line { double at; String text, small; Line(double at, String text) { this.at = at; this.text = text; } }
    /** {@code lines}: what is sung in front; {@code back}: the voices behind; {@code all}: both, as they are in the file. */
    final List<Line> lines, back = new ArrayList<Line>(), all;
    private final String language;
    /** Goes up when a translation has been added: whoever has read the old file reads it again. */
    static volatile int version = 0;
    private final int read = version;
    private static final Pattern BEHIND = Pattern.compile("(?:[(（][^()（）]*[)）][\\s,，、.。!！?？~～…]*)+");
    private Lyrics(List<Line> l, String lang) {
        all = l; language = lang;
        List<Line> front = new ArrayList<Line>(); int words = 0;
        for (Line x : l) { if (!x.text.isEmpty()) words++; if (BEHIND.matcher(x.text).matches()) back.add(x); else front.add(x); }
        if (back.size() * 2 > words) { back.clear(); front = l; }                                   // whoever wrote this one means something else with brackets
        lines = front;
    }

    /** Which translation is wanted: the one of the small subtitles, else the language the pets write in. */
    static String wanted() { String s = Lang.small(); return s != null ? s : Lang.text(); }

    /** Null: there are none. */
    static Lyrics of(File mp3) {
        String n = mp3.getPath().substring(0, mp3.getPath().lastIndexOf('.')), lang = wanted();
        try {
            File f = new File(n + ".lrc");
            if (!f.isFile()) return null;
            List<Line> l = parse(f);
            if (l.isEmpty()) return null;
            for (String other : lang.startsWith("zh") ? new String[]{lang, lang.equals("zh-TW") ? "zh-CN" : "zh-TW"} : new String[]{lang}) {
                File g = new File(n + "." + other + ".lrc");
                if (!g.isFile()) continue;
                List<Line> t = parse(g);
                for (Line x : l) for (Line y : t) if (Math.abs(x.at - y.at) < 0.06 && !y.text.isEmpty()) { x.small = other.equals(lang) ? y.text : lang.equals("zh-TW") ? S2T.convert(y.text) : T2S.convert(y.text); break; }
                break;
            }
            for (Line x : l) if (x.small != null && (x.small.equals(x.text) || Lang.typed(x.text).equals(lang.substring(0, 2)))) x.small = null;       // it is in that language already
            return new Lyrics(l, lang);
        } catch (Throwable t) { log.log(Level.WARNING, "lyrics " + mp3.getName(), t); return null; }
    }

    private static List<Line> parse(File f) throws Exception {
        List<Line> out = new ArrayList<Line>();
        double shift = 0;
        for (String s : new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).replace("\uFEFF", "").split("\r?\n")) {
            Matcher o = OFFSET.matcher(s);
            if (o.find()) { shift = Integer.parseInt(o.group(1)) / 1000.0; continue; }
            Matcher m = TIME.matcher(s);
            List<Double> at = new ArrayList<Double>();
            int end = 0;
            while (m.find() && m.start() == end) { at.add(Integer.parseInt(m.group(1)) * 60 + Double.parseDouble(m.group(2).replace(':', '.'))); end = m.end(); }
            String text = s.substring(end).replaceAll("<\\d+:[\\d.]+>", "").trim();
            for (double t : at) out.add(new Line(Math.max(0, t - shift), text));
        }
        Collections.sort(out, (a, b) -> Double.compare(a.at, b.at));
        for (int i = 1; i < out.size(); i++) if (Math.abs(out.get(i).at - out.get(i - 1).at) < 0.005 && !out.get(i).text.isEmpty() && !out.get(i - 1).text.isEmpty()) { if (out.get(i - 1).small == null) out.get(i - 1).small = out.get(i).text; out.remove(i--); }
        return out;
    }

    /** The line at this second, or -1. */
    int at(double t) { return at(lines, t); }
    static int at(List<Line> lines, double t) { int i = -1; for (int k = 0; k < lines.size() && lines.get(k).at <= t; k++) i = k; return i; }
    /** When the line goes away again: with the next one, after ten seconds at the latest. */
    double end(int i) { return end(lines, i); }
    static double end(List<Line> lines, int i) { double a = lines.get(i).at; return i + 1 < lines.size() ? Math.min(lines.get(i + 1).at, a + 10) : a + 6; }
    /** When the voices behind are through: they may go on into the next line in front, but not into the next one of their own, nor past an empty line. */
    /** The instrumental begins so many seconds later than the song the times are of. */
    void later(double seconds) { for (Line x : all) x.at += seconds; }
    double backEnd(int i) {
        Line b = back.get(i);
        double next = b.at + 6, stop = i + 1 < back.size() ? back.get(i + 1).at : Double.MAX_VALUE;
        for (Line x : lines) if (x.at > b.at) { next = Math.min(next, x.at); if (x.text.isEmpty()) { stop = Math.min(stop, x.at); break; } }
        return Math.min(stop, Math.max(next, b.at + Math.max(2, Math.min(6, b.text.length() * 0.085 + Lang.han(b.text) * 0.2))));
    }
    /** How long the words of this line take to be sung: to the next line in front, or to the voices behind if they come in after it. */
    double sungTill(int i) { double a = lines.get(i).at, e = end(i); for (Line x : back) if (x.at > a + 0.8 && x.at < e) return x.at; return e; }
    /** Were they read for the language that is set now? */
    boolean fits() { return read == version && language.equals(wanted()); }
}
