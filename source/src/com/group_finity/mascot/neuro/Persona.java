package com.group_finity.mascot.neuro;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the user can change about how they talk: the character of each of them, examples of the user's own, and what they know (settings page 「個性與提示詞」).
 * Empty setting: the text that came with the pet (examples.txt: [Persona.*], [Facts]), so that a newer version brings its newer text.
 */
final class Persona {
    private Persona() {}
    static final String NEURO = "PersonaNeuron", EVIL = "PersonaEviling", NEURO_LIKE = "TalkNeuron", EVIL_LIKE = "TalkEviling", FACTS = "Facts";
    /** Longer ones make the small model slow and forgetful. */
    static final int MOST = 1200, MOST_FACTS = 12000;

    /** As the settings show it: in the characters the user reads. */
    static String standard(String key) { return Lang.menu().equals("zh-CN") ? T2S.convert(text(key)) : text(key); }
    private static String text(String key) {
        String s = key.equals(NEURO) ? "Persona.Neuron" : key.equals(EVIL) ? "Persona.Eviling" : key.equals(FACTS) ? "Facts" : null;
        return s == null ? "" : String.join("\n", Ask.list(s));
    }
    static String tidy(String key, String v) {
        v = v == null ? "" : v.replace("\r", "").replaceAll("[ \\t]+\n", "\n").trim();
        int most = key.equals(FACTS) ? MOST_FACTS : key.equals(NEURO) || key.equals(EVIL) ? MOST : MOST_FACTS;
        return v.length() > most ? v.substring(0, most) : v;
    }
    /** What to keep: nothing when it is the text that came with the pet. */
    static String stored(String key, String v) { v = tidy(key, v); return v.equals(tidy(key, text(key))) || v.equals(tidy(key, T2S.convert(text(key)))) ? "" : v; }
    static String shown(String key) { String v = tidy(key, NeuroCfg.get(key)); return v.isEmpty() ? standard(key) : v; }

    private static String key(String set) { return "Eviling".equals(Brain.base(set)) ? EVIL : NEURO; }
    static boolean own(String set) { return !tidy(key(set), NeuroCfg.get(key(set))).isEmpty(); }
    /** For the model: always the Chinese of Taiwan, like its examples. */
    private static String used(String key) { String v = tidy(key, NeuroCfg.get(key)); return v.isEmpty() ? text(key) : S2T.convert(v); }
    /** Another character altogether, not some words more or less: then the examples that came with the pet would pull her back to the old one. */
    static boolean other(String set) { return own(set) && Ask.alikeness(of(set), text(key(set))) < 0.6; }
    static String of(String set) { return used(key(set)); }

    /** The user's own examples: 「你說的話 => 她的回答」, one in a line. */
    static List<String> examples(String set) {
        List<String> l = new ArrayList<String>();
        for (String s : NeuroCfg.get("Eviling".equals(Brain.base(set)) ? EVIL_LIKE : NEURO_LIKE).split("\n")) {
            s = S2T.convert(s.trim().replace("＝＞", "=>").replace("=＞", "=>"));
            int k = s.indexOf("=>");
            if (k > 0 && s.length() > k + 2 && !s.substring(0, k).trim().isEmpty() && !s.substring(k + 2).trim().isEmpty()) l.add(s);
        }
        return l;
    }

    /** At most n things that have to do with what was said, seen from her: 「Neuro和Evil」 -> 「Neuro和我」. */
    static List<String> facts(String set, String said, int n) {
        String t = S2T.convert(said).toLowerCase(Locale.ROOT), me = Who.name(set);
        List<Object[]> hit = new ArrayList<Object[]>();
        for (String s : used(FACTS).split("\n")) {
            int k = s.indexOf('：');
            if (k < 0) k = s.indexOf(':');
            if (k < 1 || s.trim().startsWith("#")) continue;
            double v = 0;
            for (String w : S2T.convert(s.substring(0, k)).toLowerCase(Locale.ROOT).split("[、,，;；/|]")) if (!w.trim().isEmpty() && t.contains(w.trim())) v += w.trim().length();
            if (v > 0) hit.add(new Object[]{v, S2T.convert(s.substring(k + 1)).trim().replaceAll("(?<![A-Za-z])" + me + "(?![A-Za-z])", "我")});
        }
        hit.sort((a, b) -> Double.compare((Double) b[0], (Double) a[0]));
        List<String> out = new ArrayList<String>();
        for (Object[] o : hit) if (out.size() < n) out.add((String) o[1]);
        return out;
    }
}
