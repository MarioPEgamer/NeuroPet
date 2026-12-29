package com.group_finity.mascot.neuro;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What people often have to do, like or dislike, in four languages (src/common.txt). It is right, comes at once and needs no small model; that one makes "playing valheim" of 玩原神. */
final class Common {
    private Common() {}

    private static final List<String> COLUMN = Arrays.asList("zh-TW", "en", "ja", "ko");
    /** kind + language + the words -> the row: {zh, en, ja, ko}. */
    private static final Map<String, String[]> at = new HashMap<String, String[]>();
    private static final List<String[]> all = new ArrayList<String[]>();
    /** Verb: {zh, en for a task, en for a liking, ja, ko}. */
    private static final String[][] VERBS = {{"吃", "eat", "eating", "を食べる", " 먹기"}, {"喝", "drink", "drinking", "を飲む", " 마시기"}, {"玩", "play", "playing", "をする", " 하기"}, {"看", "watch", "watching", "を見る", " 보기"},
        {"買", "buy", "buying", "を買う", " 사기"}, {"聽", "listen to", "listening to", "を聴く", " 듣기"}, {"打", "play", "playing", "をする", " 하기"}};

    private static synchronized void load() {
        if (!all.isEmpty()) return;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Common.class.getResourceAsStream("/neuro_common.txt"), StandardCharsets.UTF_8))) {
            String s;
            while ((s = r.readLine()) != null) {
                String[] p = s.split("‖");
                if (s.startsWith("#") || p.length != 5) continue;
                String[] zh = p[1].trim().split("/"), row = {zh[0].trim(), p[2].trim(), p[3].trim(), p[4].trim()};
                String k = p[0].trim();
                for (String z : zh) put(k + "0" + key(z, 0), row);
                for (int i = 1; i < 4; i++) put(k + i + key(row[i], i), row);
                for (String z : zh) all.add(new String[]{k, z.trim(), row[1], row[2], row[3]});
            }
        } catch (Throwable t) { Logger.getLogger(Common.class.getName()).log(Level.WARNING, "common words", t); }
        if (all.isEmpty()) all.add(new String[]{"-", "\u0000", "", "", ""});
    }
    private static void put(String k, String[] row) { if (!at.containsKey(k)) at.put(k, row); }

    private static String key(String s, int lang) {
        s = s.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s　]+", " ").replaceAll("[。.!！~～]+$", "").replace('臺', '台');
        if (lang == 1) s = s.replaceAll("^(?:to |go |the |a |an |some |my |your )+", "").replaceAll("\\b(?:my|your|the) ", "");
        return lang == 0 || lang == 2 ? s.replace(" ", "") : s;
    }

    /** These words in another language, or null when they are not in the list. {@code task}: something to be done, else something that is liked or not. */
    static String find(String what, String from, String to, boolean task) {
        load();
        int a = COLUMN.indexOf(from), b = COLUMN.indexOf(to);
        if (a < 0 || b < 0) return null;
        String s = key(what, a);
        if (a == 0) s = s.replaceAll("^(?:(?:去|要|該|快|記得|開始|準備)(?=.{2}))+", "").replaceAll("(?:了|喔|啦|吧)$", "");
        String x = whole(key(what, a), a, b, task);
        if (x == null) x = whole(s, a, b, task);
        return x != null ? x : a == 0 ? verb(s, b, task) : a == 1 && b == 0 ? back(s, task) : null;
    }
    private static String whole(String s, int a, int b, boolean task) {
        String[] r = at.get((task ? "t" : "l") + a + s);
        if (r == null) r = at.get("n" + a + s);
        return r == null ? null : r[b];
    }
    /** 「牛奶跟雞蛋」 */
    private static String things(String s, int b) {
        String[] p = s.split("跟|和|、|還有|與");
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < p.length; i++) {
            String[] r = at.get("n0" + p[i]);
            if (r == null) return null;
            t.append(i == 0 ? "" : b == 1 ? i == p.length - 1 ? " and " : ", " : b == 2 ? "と" : ", ").append(r[b]);
        }
        return p.length == 0 ? null : t.toString();
    }
    private static String verb(String s, int b, boolean task) {
        for (String[] v : VERBS) {
            if (!s.startsWith(v[0]) || s.length() < 2) continue;
            String n = things(s.substring(1).replaceAll("^(?:一下|個|一?[點些])", ""), b);
            if (n == null) return null;
            return b == 1 ? v[task ? 1 : 2] + " " + n : task ? n + v[b + 1] : n;
        }
        return null;
    }
    /** "playing Genshin Impact" -> 「玩原神」 */
    private static String back(String s, boolean task) {
        for (String[] v : VERBS) {
            String w = v[task ? 1 : 2] + " ";
            if (!s.startsWith(w)) continue;
            String[] r = at.get("n1" + key(s.substring(w.length()), 1));
            return r == null ? null : v[0] + r[0];
        }
        return null;
    }

    /** Rows whose words are part of these: the small model does the rest right when it knows them. {here, there} */
    static List<String[]> inside(String what, String from, String to, int most) {
        load();
        int a = COLUMN.indexOf(from), b = COLUMN.indexOf(to);
        List<String[]> l = new ArrayList<String[]>();
        if (a < 0 || b < 0) return l;
        String s = " " + key(what, a) + " ";
        for (String[] r : all) {
            String w = key(r[a + 1], a);
            if (w.length() < 2 || !(a == 1 || a == 3 ? s.contains(" " + w + " ") : s.contains(w))) continue;
            boolean known = false;
            for (String[] x : l) known |= key(x[0], a).contains(w);
            if (!known) l.add(new String[]{r[a + 1], r[b + 1]});
        }
        java.util.Collections.sort(l, (x, y) -> y[0].length() - x[0].length());
        return l.size() > most ? new ArrayList<String[]>(l.subList(0, most)) : l;
    }
}
