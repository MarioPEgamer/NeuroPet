package com.group_finity.mascot.neuro;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Something in the user's own words (what is to be done, what they like) that stands in the middle of a line in any language. */
class Words {
    /** As it was typed, and in which language (zh, en, ja, ko); "" when there is nothing. */
    String what = "", lang = "en";
    /** The same in other languages: "en" -> "bring in the laundry". */
    final Map<String, String> in = new LinkedHashMap<String, String>();

    void like(Words o) { what = o.what; lang = o.lang; in.putAll(o.in); }

    /** In this language if possible, and as she says it: 「打電話給我媽」 -> 「打電話給你媽」. */
    String words(String l) {
        boolean zh = l.startsWith("zh");
        if (zh && lang.equals("zh")) return l.equals("zh-CN") ? T2S.convert(turned(S2T.convert(what), "zh")) : turned(S2T.convert(what), "zh");
        if (l.equals(lang)) return turned(what, lang);
        String t = in.get(zh ? "zh-TW" : l);
        return t == null ? turned(what, lang) : l.equals("zh-CN") ? T2S.convert(t) : t;
    }

    private static boolean same(String a, String b) { return a.equals(b) || a.startsWith("zh") && b.startsWith("zh"); }

    /** Makes the words for the languages that are shown and spoken. Only when the user can read their own words as well: a wrong translation must not be all that is left of them. */
    void translate(String[][] examples) {
        if (what.isEmpty() || examples == null) return;
        String own = lang.equals("zh") ? "zh-TW" : lang;
        boolean seen = same(Lang.text(), own) || Lang.small() != null && same(Lang.small(), own);
        Set<String> want = new LinkedHashSet<String>();
        if (seen && !same(Lang.text(), own)) want.add(Lang.text());
        if (seen && Lang.small() != null && !same(Lang.small(), own)) want.add(Lang.small());
        if (LiveVoice.wanted() && !same(Lang.voice(), own)) want.add(Lang.voice());
        for (String l : want) {
            String to = l.startsWith("zh") ? "zh-TW" : l;
            if (in.containsKey(to)) continue;
            String t = Ask.note(turned(lang.equals("zh") ? S2T.convert(what) : what, lang), own, to, examples);
            if (t != null) in.put(to, t);
        }
    }

    /** For the file: "en=bring in the laundry|ja=…". */
    String others() {
        StringBuilder t = new StringBuilder();
        for (Map.Entry<String, String> e : in.entrySet()) t.append(t.length() > 0 ? "|" : "").append(e.getKey()).append('=').append(flat(e.getValue()).replace('|', '/'));
        return t.toString();
    }
    void others(String s) { for (String t : s.split("\\|")) { int k = t.indexOf('='); if (k > 0) in.put(t.substring(0, k).trim(), t.substring(k + 1).trim()); } }
    /** Between a word and what belongs to it. */
    static String colon(String lang) { return lang.equals("en") || lang.equals("ko") ? ": " : "："; }
    static String flat(String s) { return s.replaceAll("[\\t\\r\\n]+", " ").trim(); }

    private static final Pattern PERSON = Pattern.compile("\\b(I'm|I am|I've|I have to|I|me|my|mine|myself|you're|you are|you|your|yours|yourself)\\b", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> TURN = new java.util.HashMap<String, String>();
    static { for (String x : "i'm=you're|i am=you are|i've=you've|i have to=you have to|i=you|me=you|my=your|mine=yours|myself=yourself|you're=I'm|you are=I am|you=me|your=my|yours=mine|yourself=myself".split("\\|")) TURN.put(x.substring(0, x.indexOf('=')), x.substring(x.indexOf('=') + 1)); }
    /** From the user's mouth to hers: "call my mom" -> "call your mom", 「餵你」 -> 「餵我」. */
    static String turned(String s, String lang) {
        if (lang.equals("zh")) {
            StringBuilder b = new StringBuilder();
            for (char c : s.toCharArray()) b.append(c == '我' ? '你' : c == '你' || c == '妳' ? '我' : c);
            return b.toString();
        }
        if (!lang.equals("en")) return s;
        Matcher m = PERSON.matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, TURN.get(m.group().toLowerCase(Locale.ROOT)));
        return m.appendTail(b).toString();
    }

    private static final Set<String> SMALL = new HashSet<String>(java.util.Arrays.asList(("the and are you your yours that this with for was were have has had about what where when who how why is my mine not can could will would should did does put left leave remember forget know tell said "
        + "please one thing thing's from into all any some there here his her its our their but just now then than them they she him").split(" ")));
    /** The pieces of a text that carry its meaning: words of Latin letters, pairs of other characters. */
    private static Set<String> pieces(String s) {
        Set<String> out = new HashSet<String>();
        s = S2T.convert(When.half(s)).toLowerCase(Locale.ROOT);
        Matcher m = Pattern.compile("[a-z0-9']{2,}|[^\\s\\p{P}\\p{S}a-z0-9]+").matcher(s);
        while (m.find()) {
            String w = m.group();
            if (w.charAt(0) < 0x250) { if (w.length() > 2 && !SMALL.contains(w)) out.add(w.length() > 3 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w); continue; }
            if (w.length() == 1) out.add(w);
            for (int i = 0; i + 2 <= w.length(); i++) out.add(w.substring(i, i + 2));
        }
        return out;
    }
    /** How much they have in common; 0 nothing. */
    static int alike(String a, String b) { Set<String> x = pieces(a); x.retainAll(pieces(b)); return x.size(); }
    /** How much this has to do with the words of a question, in any language it is known in. */
    int about(String s) { int n = alike(what, s); for (String t : in.values()) n = Math.max(n, alike(t, s)); return n; }
}
