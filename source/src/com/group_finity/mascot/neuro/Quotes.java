package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sentences the user has pasted into the settings (OwnQuotes, one in a line): now and then one of them says one, word for word. */
final class Quotes {
    private Quotes() {}
    static final int MOST = 20000, LONGEST = 160;
    /** How often, when somebody talks to himself. */
    static double chance = 0.14;
    private static final Pattern WHO = Pattern.compile("^(neuro|evil)\\s*[:：]\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    private static final ArrayDeque<String> last = new ArrayDeque<String>();

    static String tidy(String v) { v = v == null ? "" : v.replace("\r", "").replaceAll("[ \\t]+\n", "\n").replaceAll("\n{3,}", "\n\n").trim(); return v.length() > MOST ? v.substring(0, MOST) : v; }

    /** What this one may say. 「Evil: …」 is for Evil only. */
    static List<String> of(String set) {
        List<String> l = new ArrayList<String>(); boolean evil = "Eviling".equals(Brain.base(set));
        for (String s : NeuroCfg.get("OwnQuotes").split("\n")) {
            s = s.trim(); if (s.isEmpty() || s.startsWith("#")) continue;
            Matcher m = WHO.matcher(s); if (m.matches()) { if (evil != m.group(1).equalsIgnoreCase("evil")) continue; s = m.group(2).trim(); }
            if (s.length() <= LONGEST && !l.contains(s)) l.add(s);
        }
        return l;
    }

    /** One that has not been heard for the longest time, or null. */
    static synchronized String pick(String set) {
        List<String> l = of(set); if (l.isEmpty()) return null;
        List<String> n = new ArrayList<String>(l); n.removeAll(last);
        String s = n.isEmpty() ? null : n.get(Brain.rnd.nextInt(n.size()));
        if (s == null) for (String o : last) if (l.contains(o)) { s = o; break; }      // all of them have been: the oldest
        last.remove(s); last.addLast(s); while (last.size() > 400) last.pollFirst();
        return s;
    }

    /** Says one. Off the event thread: the voice takes a moment. */
    static boolean say(Mascot m) {
        final String set = Brain.base(m.getImageSet()), s = "Tuteling".equals(set) ? null : pick(set); if (s == null) return false;
        // as it was pasted, in big and aloud; only the small words under it are a translation, if there is one
        Lang.learn(set, s, Lang.text(), s); Lang.learn(set, s, Lang.voice(), s);
        if (Lang.small() != null && Lang.in(set, s, Lang.small()) == null && Brain.llmAllowed()) Ask.translated(set, s, false);
        if (LiveVoice.can(set)) LiveVoice.prepare(set, s, false, 0, 12000);
        Brain.chatLine(m, s, true, null);
        return true;
    }
}
