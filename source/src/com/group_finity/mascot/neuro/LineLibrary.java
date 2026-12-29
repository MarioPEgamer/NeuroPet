package com.group_finity.mascot.neuro;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Built-in line library: conf/neuro_lines.txt (falls back to the copy inside the jar). */
public final class LineLibrary {
    private static final Logger log = Logger.getLogger(LineLibrary.class.getName());
    private static final Random rnd = new Random();
    private static Map<String, List<String>> sections = new HashMap<String, List<String>>();

    private LineLibrary() {}

    public static synchronized void load() {
        Map<String, List<String>> s = new HashMap<String, List<String>>();
        InputStream in = null;
        try {
            File f = new File("./conf/neuro_lines.txt");
            in = f.exists() ? new FileInputStream(f) : LineLibrary.class.getResourceAsStream("/neuro_lines.txt");
            if (in != null) parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)), s);
        } catch (Throwable t) {
            log.log(Level.WARNING, "line library load failed", t);
        } finally {
            try { if (in != null) in.close(); } catch (Exception e) { }
        }
        sections = s;
    }

    public static void parse(BufferedReader r, Map<String, List<String>> s) throws java.io.IOException {
        String sec = null, line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.startsWith("\uFEFF")) line = line.substring(1);
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[") && line.endsWith("]")) { sec = line.substring(1, line.length() - 1).trim(); continue; }
            if (sec == null) continue;
            List<String> l = s.get(sec);
            if (l == null) { l = new ArrayList<String>(); s.put(sec, l); }
            l.add(line);
        }
    }

    public static synchronized List<String> section(String name) {
        List<String> l = sections.get(name);
        return l == null ? new ArrayList<String>() : new ArrayList<String>(l);
    }

    // ------------------------------------------------------------ no repeats

    /** A line is not used again for this long as long as there is another one. */
    static final long FRESH_MS = 45 * 60000L;
    /** The same for a whole talk, for what belongs to a day, and for the nice things: one remembers them longer. */
    static final long TALK_FRESH_MS = 3 * 3600000L;
    private static long fresh(String category) { return category.startsWith("when.") || category.equals("close") ? TALK_FRESH_MS : FRESH_MS; }
    private static final Map<String, Long> used = new HashMap<String, Long>();       // "set<TAB>text" -> when it was last picked
    /** Test hook: added to the clock. */
    public static volatile long mockLater = 0;

    /** One that was not said for that long; if there is none, null (onlyFresh) or one of those said longest ago. */
    private static String freshest(final String set, List<String> l, boolean onlyFresh, long fresh) {
        final long now = System.currentTimeMillis() + mockLater;
        List<String> c = new ArrayList<String>();
        for (String x : l) { Long t = used.get(set + "\t" + x); if (t == null || now - t > fresh) c.add(x); }
        if (c.isEmpty()) {
            if (onlyFresh || l.isEmpty()) return null;
            c.addAll(l);
            java.util.Collections.sort(c, (a, b) -> Long.compare(used.get(set + "\t" + a), used.get(set + "\t" + b)));
            c = c.subList(0, (c.size() + 1) / 2);
        }
        String p = c.get(rnd.nextInt(c.size()));
        used.put(set + "\t" + p, now);
        return p;
    }

    /** Line from "Set.category", the least worn one; null when there is none. */
    public static synchronized String pick(String set, String category) {
        List<String> l = sections.get(set + "." + category);
        if ((l == null || l.isEmpty()) && category.startsWith("reply.")) l = sections.get(set + ".reply.unknown");
        if (l == null || l.isEmpty()) return null;
        return freshest(set, l, false, fresh(category));
    }

    /** What was recorded for a line with a name in it: 「你在用「{w}」對吧？」 -> 「你在用這個對吧？」. */
    static String recorded(String line) { return line.replace("「{w}」", "這個").replace("{w}", "這個"); }

    /** Is there a line of this kind that was not said lately? */
    static synchronized boolean hasFresh(String set, String category) {
        List<String> l = sections.get(set + "." + category);
        long now = System.currentTimeMillis() + mockLater;
        if (l != null) for (String x : l) { Long t = used.get(set + "\t" + x); if (t == null || now - t > fresh(category)) return true; }
        return false;
    }

    // ------------------------------------------------------------ what kind of program is that?

    /** Does the title contain the keyword? "=word" means the whole title; Latin words have to stand alone ("line" is not in "online"). */
    static boolean hit(String low, String kw) {
        kw = kw.trim().toLowerCase(Locale.ROOT);
        if (kw.isEmpty()) return false;
        if (kw.startsWith("=")) return low.trim().equals(kw.substring(1));
        for (int i = low.indexOf(kw); i >= 0; i = low.indexOf(kw, i + 1)) {
            int e = i + kw.length();
            if ((i == 0 || !latin(kw.charAt(0)) || !latin(low.charAt(i - 1))) && (e >= low.length() || !latin(kw.charAt(kw.length() - 1)) || !latin(low.charAt(e)))) return true;
        }
        return false;
    }
    private static boolean latin(char c) { return c >= 'a' && c <= 'z' || c >= '0' && c <= '9'; }

    /** Topic id from the [Topics] section ("id = keyword|keyword", first match wins), or "other". */
    public static synchronized String topic(String title, String windowClass) {
        String low = title == null ? "" : title.toLowerCase(Locale.ROOT), cn = T2S.convert(low), cls = windowClass == null ? "" : "@" + windowClass.toLowerCase(Locale.ROOT);
        List<String> l = sections.get("Topics");
        if (l != null) for (String rule : l) {
            int k = rule.indexOf('=');
            if (k <= 0) continue;
            String id = rule.substring(0, k).trim();
            for (String kw : rule.substring(k + 1).split("\\|")) if (hit(low, kw) || hit(cn, T2S.convert(kw)) || kw.trim().equals(cls)) return id;             // (a title in simplified characters is the same program; "@name": the class of the window)
            if (id.equals("petdev") && "CabinetWClass".equals(windowClass)) return "files";       // a folder window, whatever the folder is called
        }
        return "other";
    }

    /** Like topic(), but tells unknown programs apart by the last part of the title ("Report - SomeApp" -> SomeApp). */
    public static String topicKey(String title, String windowClass) {
        String t = topic(title, windowClass);
        if (!t.equals("other")) return t;
        String app = title == null ? "" : title.substring(Math.max(title.lastIndexOf(" - "), title.lastIndexOf(" \u2013 ")) + 1);
        return "other:" + app.replaceAll("[0-9\uff10-\uff19:\uff1a/().%\\[\\]\\s-]+", "").toLowerCase(Locale.ROOT);
    }

    /** A comment on the window that was not used lately, or null when all of them were (then talk about something else). */
    public static synchronized String desktopLine(String set, String title, String windowClass) {
        if (title == null) return null;
        List<String> l = new ArrayList<String>();
        String low = title.toLowerCase(Locale.ROOT), any = null;
        List<String> rules = sections.get(set + ".desktop");                 // own rules of the user: "keyword|keyword => line"
        if (rules != null) for (String rule : rules) {
            int k = rule.indexOf("=>");
            if (k < 0) continue;
            String keys = rule.substring(0, k).trim(), text = rule.substring(k + 2).trim();
            if (keys.equals("*")) { any = text; continue; }
            for (String kw : keys.split("\\|")) if (hit(low, kw)) { l.add(text); break; }
        }
        String topic = topic(title, windowClass);
        List<String> t = sections.get(set + ".desktop." + topic);
        if (t != null) l.addAll(t);
        if (l.isEmpty()) { t = sections.get(set + ".desktop.other"); if (t != null) l.addAll(t); }
        if (l.isEmpty() && any != null) l.add(any);
        return freshest(set, l, true, FRESH_MS);
    }

    /** A squabble, a make-up or a talk ("N:...|E:...|T:..."): list of {set, text}. One that was not played lately. */
    public static List<String[]> script(String section) { return script(section, true, false); }

    /** {@code turtle}: it is there and can take part. {@code onlyFresh}: nothing at all when every one of them was played lately. */
    static synchronized List<String[]> script(String section, boolean turtle, boolean onlyFresh) {
        List<String> l = new ArrayList<String>();
        for (String s : section(section)) if (turtle || !("|" + s).replace(" ", "").contains("|T:")) l.add(s);
        List<String[]> out = new ArrayList<String[]>();
        String one = l.isEmpty() ? null : freshest("talk", l, onlyFresh, TALK_FRESH_MS);
        if (one != null) for (String part : one.split("\\|")) {
            part = part.trim();
            String set = part.startsWith("N:") ? "Neuron" : part.startsWith("E:") ? "Eviling" : part.startsWith("T:") ? "Tuteling" : null;
            if (set != null && part.length() > 2) out.add(new String[]{set, part.substring(2).trim()});
        }
        return out;
    }

    public static synchronized int size() {
        int n = 0;
        for (List<String> l : sections.values()) n += l.size();
        return n;
    }
}
