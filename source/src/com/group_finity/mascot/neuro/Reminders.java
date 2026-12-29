package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.awt.Point;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 「30 分鐘後叫我收衣服」: what the user wants to be reminded of. When it is time, one of them runs to the mouse and says it, and a card stays in the corner until it is clicked.
 * Everything is found by rules (the small model invents times); it is only asked to translate what is to be done. Kept in conf/reminders.tsv, so it is still there after a restart.
 */
final class Reminders {
    private static final Logger log = Logger.getLogger(Reminders.class.getName());

    static final class Item extends Words {
        long due;
        String every = "";
        /** Who was asked: Neuron, Eviling, Tuteling. */
        String who = "Neuron";
        /** To wake somebody up. */
        boolean wake = false;
        /** The line that will be said, and its voice (see ready). */
        String line = null, words = null; byte[] voice = null;
        long tried = 0;

        Item() {}
        Item(Item o) { due = o.due; every = o.every; who = o.who; wake = o.wake; like(o); }
    }

    private static final List<Item> items = new ArrayList<Item>();      // lock: itself; the next one first
    private static volatile boolean loaded = false;
    /** Test hooks: added to the clock; no windows, only what would be in them. */
    static volatile long mockLater = 0;
    static volatile boolean noCards = false;
    /** Test hook: how long the minutes between saying it and saying it again are. */
    static volatile long minute = 60000;
    static final List<String> told = Collections.synchronizedList(new ArrayList<String>());
    /** The ones that have come up, the last one first, for 「再五分鐘」. */
    private static volatile Item last = null;
    private static volatile long lastAt = 0;

    private Reminders() {}

    static long now() { return System.currentTimeMillis() + mockLater; }
    static List<Item> list() { synchronized (items) { return new ArrayList<Item>(items); } }
    static boolean any() { synchronized (items) { return !items.isEmpty(); } }

    // ------------------------------------------------------------ kept in a file

    static File file() { return new File("./conf/reminders.tsv"); }
    private static final String HEAD = "# 要提醒你的事：時間、重複（d 每天、w 每週、wd 平日、s1800 每 1800 秒）、誰來叫、語言、alarm＝叫你起床、內容、翻譯，中間用 Tab 隔開。桌寵關著的時候才能改。\n"
        + "# What you want to be reminded of: when, again (d every day, w every week, wd workdays, s1800 every 1800 s), who tells you, language, alarm, what, translations; divided by tabs. Only change it while the pet is closed.\n";

    static void load() {
        List<Item> l = new ArrayList<Item>();
        File f = file();
        if (f.isFile()) try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            SimpleDateFormat d = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            String s;
            while ((s = r.readLine()) != null) {
                if (s.startsWith("\uFEFF")) s = s.substring(1);
                String[] p = s.split("\t", -1);
                if (s.startsWith("#") || p.length < 6) continue;
                try {
                    Item i = new Item();
                    i.due = d.parse(p[0].trim()).getTime();
                    i.every = p[1].trim().matches("d|w|wd|s\\d+") ? p[1].trim() : "";
                    i.who = p[2].trim().isEmpty() ? "Neuron" : p[2].trim(); i.lang = p[3].trim(); i.wake = p[4].trim().equals("alarm"); i.what = p[5].trim();
                    if (p.length > 6) i.others(p[6]);
                    l.add(i);
                } catch (Exception e) { log.warning("reminder not understood: " + s); }
            }
        } catch (Throwable t) { log.log(Level.WARNING, "reminders", t); }
        synchronized (items) { items.clear(); items.addAll(l); sort(); }
        loaded = true;
    }

    private static void sort() { Collections.sort(items, (a, b) -> Long.compare(a.due, b.due)); }

    private static void store() {
        try {
            StringBuilder b = new StringBuilder(HEAD);
            SimpleDateFormat d = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            synchronized (items) {
                sort();
                for (Item i : items) b.append(d.format(new Date(i.due))).append('\t').append(i.every).append('\t').append(i.who).append('\t').append(i.lang).append('\t').append(i.wake ? "alarm" : "").append('\t').append(Words.flat(i.what)).append('\t').append(i.others()).append('\n');
            }
            File f = file(), n = new File(f.getPath() + ".new");
            java.nio.file.Files.write(n.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
            java.nio.file.Files.move(n.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable t) { log.log(Level.WARNING, "reminders", t); }
    }

    static void add(Item i) { synchronized (items) { items.add(i); while (items.size() > 200) items.remove(items.size() - 1); } store(); changed(); }
    static void remove(Item i) { synchronized (items) { items.remove(i); } store(); changed(); }
    /** For an open settings page. */
    static volatile Runnable watcher = null;
    private static void changed() { Runnable r = watcher; if (r != null) try { r.run(); } catch (Throwable t) { } }

    // ------------------------------------------------------------ what was asked for

    static final class Request {
        /** set, when (a time is missing), list, cancel, which (several fit), more (once again later), past */
        String kind;
        When when;
        String what = "", lang = "en";
        boolean wake, all;
        /** For cancel: which ones; for more: the one that has just come up. */
        List<Item> which = new ArrayList<Item>();
    }

    private static Pattern p(String re) { return Pattern.compile(re); }
    private static final Pattern
        TIMER = p("倒?計時|倒數|定時|鬧鐘|番茄鐘|\\btimer\\b|\\bcount ?down\\b|\\bstopwatch\\b|タイマー|計って|測って|はかって|カウントダウン|타이머|카운트다운"),
        WAKE = p("起床|叫醒|睡醒|醒來|叫我起來|\\bwake\\b|\\bget up\\b|\\bwaking\\b|起こして|起きる|起きて|目覚まし|깨워|일어나|기상"),
        POMODORO = p("番茄鐘|\\bpomodoro\\b|ポモドーロ|뽀모도로"),

        ZH_CANCEL = p("(?:取消|刪掉|刪除|刪了|移除|停止|停掉|關掉|關閉|清掉|清空)[^。！!？?]*(?:提醒|鬧鐘|計時|倒數|定時|番茄鐘)|(?:提醒|鬧鐘|計時|倒數|番茄鐘)[^，,。]{0,6}(?:取消|刪掉|刪除|不要了|不用了|關掉|停掉|停止)|(?:不用|不要|別|不必|不需要)再?(?:提醒|叫醒)我?|(?:不用|不要|別|不必)再?叫我(?:起床|起來|了|$)"),
        ZH_LIST = p("(?:有|設|定|記)了?(?:哪些|什麼|幾個|多少)[^，,。]{0,4}(?:提醒|鬧鐘|計時)|(?:提醒|鬧鐘|計時|倒數)(?:清單|列表|有哪些|有什麼|還有|設了)|(?:看看?|看一下|列出|顯示|查)[^，,。]{0,6}(?:提醒|鬧鐘|計時)"),
        LEFT = p("(?:還剩|剩下?|還有)(?:多久|幾分|多少時間|幾秒|幾個?小時)|\\bhow (?:much time|long|many minutes)(?: is| are)? ?(?:left|remaining|to go)|\\btime left\\b|(?:あと|残り)\\s*(?:何分|何秒|何時間|どのくらい|どれくらい)|(?:몇\\s?분|얼마나|몇\\s?초)\\s?(?:남았|남은)"),
        ZH_TIMED = p("(?:叫|喊|通知|告訴|戳|吵)(?:一下)?我|叫醒我|(?:跟|和|對)我(?:說|講)|提醒|鬧鐘|計時|倒數|定時|番茄鐘|(?:別|不要)讓我忘|再叫"),
        ZH_ASKS = p("提醒(?:一下)?我(?!了|過)|(?:設|定|調|開)(?:定|個|一個|一下|好)*(?:鬧鐘|提醒|計時|定時|倒數)|叫我(?:起床|起來)|叫醒我|幫我(?:倒?計時|倒數|定時)|番茄鐘|^(?:倒?計時|倒數|鬧鐘|提醒)(?:器|一下|我|吧|[\\s！!。~～])*$"),
        ZH_NOT = p("謝謝|感謝|剛剛|剛才|昨天|昨晚|之前|已經|沒有?(?:提醒|叫)我|為什麼|怎麼(?:沒|不)|(?:他|她|它|牠|媽|爸|老闆|老師|朋友|同學|同事|主管|客戶|女友|男友|老婆|老公|姊|哥|弟|學長|教授|別人|有人)[^，,。]{0,8}(?:叫|提醒|跟|告訴|通知|喊)我"),
        ZH_MORE = p("^(?:好[啦喔吧]?|嗯|知道了)?[，,。\\s]*(?:再|晚點再|待會再|等等再|等一下再|等下再)|再(?:叫|提醒)|貪睡"),
        ZH_LATER = p("晚點|待會|等等|等一下|等下|一下下"),

        EN_CANCEL = p("\\b(?:cancel|delete|remove|stop|clear|turn off|kill|forget|never ?mind|scrap|drop|undo)\\b[^.!?]*\\b(?:reminders?|timers?|alarms?|countdown)\\b|\\b(?:don't|do not|stop) (?:remind|wak)(?:e|ing)? ?me\\b|\\bno need to (?:remind|wake) me\\b|\\b(?:reminders?|timers?|alarms?)\\b[^.!?]{0,12}\\boff\\b"),
        EN_LIST = p("\\b(?:what|which|show|list|any|see|how many|do i have)\\b[^.!?]*\\b(?:reminders|timers|alarms|reminder list)\\b|\\bwhat (?:do|should) (?:you|i) (?:have to )?remind me\\b|^(?:my )?reminders[?!.]*$"),
        EN_TIMED = p("\\bremind(?:er)?\\b|\\bwake me\\b|\\b(?:tell|ping|alert|notify|poke|nudge|call|buzz|warn|yell at|shout at) me\\b|\\blet me know\\b|\\btimer\\b|\\balarm\\b|\\bcount ?down\\b|\\bdon't let me forget\\b|\\bpomodoro\\b"),
        EN_ASKS = p("\\bremind me\\b(?! of (?:my|your|a|an|the|that|this|when|how)\\b)|\\b(?:set|start|make|create|put|add|give me|need)\\b[^.!?]*\\b(?:timer|alarm|reminder|countdown)\\b|\\bwake me\\b|\\bdon't let me forget\\b|^(?:timer|reminder|alarm)[!. ]*$|\\bpomodoro\\b"),
        EN_NOT = p("\\bthank(?:s| you)\\b(?=.*\\b(?:reminding|waking|reminder)\\b)|\\breminds me\\b|\\breminded\\b|\\bdid you remind\\b|\\byesterday\\b|\\bmy alarm (?:went|didn't|did not|is|was|rang|never)\\b|\\b(?:he|she|they|mom|dad|boss|friend|someone|somebody|doctor|teacher|it|who|why|always|never)\\b[^,.!?]{0,20}\\b(?:tell|told|call|wake|woke|remind|notify|alert|ping|let) me\\b"),
        EN_MORE = p("\\bsnooze\\b|\\b(?:more|another)\\b[^.!?]{0,14}$|\\bagain\\b|^(?:just |ok(?:ay)? )?(?:five|ten|\\d+) (?:more )?(?:minutes?|mins?)(?: more)?(?: please| pls)?[.! ]*$"),
        EN_LATER = p("\\blater\\b|\\bin a (?:bit|while|moment)\\b|\\bsnooze\\b"),

        JA_CANCEL = p("(?:リマインド|リマインダー|タイマー|アラーム|目覚まし)[^。]{0,8}(?:キャンセル|取り消|取消|消し|やめ|止め|とめ|いらない|オフ|削除|解除)|(?:起こさ|教え|知らせ)なくて(?:も)?(?:いい|大丈夫)"),
        JA_LIST = p("(?:リマインド|リマインダー|タイマー|アラーム)[^。]{0,8}(?:一覧|リスト|見せて|みせて|ある[?？]|何が|なにが|いくつ)"),
        JA_TIMED = p("リマインド|リマインダー|思い出させ|アラーム|目覚まし|タイマー|起こして|教えて|おしえて|知らせて|声(?:を)?かけて|呼んで|言って|計って|測って|はかって|カウントダウン|ポモドーロ"),
        JA_ASKS = p("リマインドして|リマインダー(?:を)?(?:セット|設定|お願い|かけて)|思い出させて|(?:アラーム|タイマー|目覚まし)(?:を)?(?:セット|設定|かけて|お願い|つけて|入れて)|起こして|忘れないように(?:教|言|声)|ポモドーロ"),
        JA_NOT = p("ありがと|昨日|さっき|鳴らなかった|鳴った|教えてくれた"),
        JA_MORE = p("スヌーズ|(?:あと|もう)\\s*[^、。]{0,6}(?:分|時間)(?:だけ)?[！!。]*$|もう(?:一度|一回|いちど|いっかい)|また(?:教|起こ|声|言)"),
        JA_LATER = p("あとで|後で|スヌーズ|ちょっと"),

        KO_CANCEL = p("(?:알림|알람|타이머)[^.]{0,8}(?:취소|꺼|지워|삭제|그만|멈춰|필요\\s?없)|안\\s?(?:깨워|알려)\\s?(?:줘도|도)\\s?(?:돼|되|괜찮)"),
        KO_LIST = p("(?:알림|알람|타이머)[^.]{0,8}(?:목록|리스트|보여|뭐|몇\\s?개)"),
        KO_TIMED = p("알람|알림|타이머|깨워|상기시켜|리마인드|리마인더|카운트다운|알려\\s?(?:줘|주|달|줄)|말해\\s?(?:줘|주|줄)|불러\\s?(?:줘|주|줄)|까먹지|잊지\\s?않게|뽀모도로"),
        KO_ASKS = p("(?:알람|알림|타이머)(?:을|를)?\\s*(?:맞춰|설정|켜|해)|깨워\\s?(?:줘|주|줄)|상기시켜|까먹지\\s?않게|잊지\\s?않게|리마인드|뽀모도로"),
        KO_NOT = p("고마워|고맙|어제|아까|안\\s?울렸|울렸"),
        KO_MORE = p("만\\s*더|스누즈|다시\\s*(?:알려|깨워|불러|말해)|한\\s*번\\s*더"),
        KO_LATER = p("이따|나중에|조금\\s*있다|스누즈"),
        ALL_OF_THEM = p("全部|所有|都|通通|每個|\\b(?:all|every|everything|both)\\b|ぜんぶ|すべて|全て|모두|전부|다\\s?(?:취소|꺼|지워)");

    /** The question that is still open: 「什麼時候叫你？」 (when), 「要取消哪一個？」 (which). */
    private static volatile Request open = null;
    private static volatile long openUntil = 0;
    private static void ask(Request r) { open = r; openUntil = now() + 120000; }
    static void forgetQuestion() { open = null; }

    /** What the user wants, or null when it is not about reminders at all. */
    static Request read(String raw) {
        if (raw == null || raw.trim().isEmpty() || !NeuroCfg.on("Reminders")) return null;
        String text = When.half(raw.trim()), lang = Lang.typed(text), s = When.plain(text, lang);
        if (text.length() > 200) return null;
        boolean en = lang.equals("en"), ja = lang.equals("ja"), ko = lang.equals("ko");
        long now = now();
        Request q = now < openUntil ? open : null;
        Request r = new Request();
        r.lang = lang;
        boolean timer = TIMER.matcher(s).find();
        r.wake = WAKE.matcher(s).find();
        boolean timed = (en ? EN_TIMED : ja ? JA_TIMED : ko ? KO_TIMED : ZH_TIMED).matcher(s).find(), not = (en ? EN_NOT : ja ? JA_NOT : ko ? KO_NOT : ZH_NOT).matcher(s).find();

        // which one was meant?
        if (q != null && q.kind.equals("which")) {
            List<Item> l = chosen(s, text, lang, q.which);
            if (!l.isEmpty()) { r.kind = "cancel"; r.which = l; r.all = l.size() > 1; return r; }
        }
        if ((en ? EN_CANCEL : ja ? JA_CANCEL : ko ? KO_CANCEL : ZH_CANCEL).matcher(s).find()) {
            r.kind = "cancel";
            List<Item> l = list();
            if (ALL_OF_THEM.matcher(s).find()) { r.which = l; r.all = true; return r; }
            r.which = l.size() < 2 ? l : chosen(s, text, lang, l);
            if (l.size() > 1 && r.which.isEmpty()) { r.kind = "which"; r.which = l; }
            return r;
        }
        if ((en ? EN_LIST : ja ? JA_LIST : ko ? KO_LIST : ZH_LIST).matcher(s).find() || any() && LEFT.matcher(s).find()) { r.kind = "list"; return r; }
        if (not) return null;

        When w = When.find(text, lang, now, timer, r.wake || q != null && q.wake);
        if (w == null && POMODORO.matcher(s).find()) { w = When.find("25 分鐘後", "zh", now, true, false); w.rest = ""; }
        // 「再五分鐘」, after one has come up
        if (last != null && now - lastAt < 30 * 60000L && (en ? EN_MORE : ja ? JA_MORE : ko ? KO_MORE : ZH_MORE).matcher(s).find()) {
            boolean later = (en ? EN_LATER : ja ? JA_LATER : ko ? KO_LATER : ZH_LATER).matcher(s).find();
            if (w == null && later) w = When.find("10 分鐘後", "zh", now, true, false);
            if (w != null && w.length > 0 && w.every.isEmpty() && (w.rest.isEmpty() || later || what(w.rest, lang).replaceAll("(?i)[\\s，,。.！!～~]|再|我|睡|玩|讓|給|一次|就好|more|another|again|please|just|あと|もう|また|だけ|一度|一回|만|더|다시|snooze", "").length() <= 1)) {
                r.kind = "more"; r.when = w; r.which.add(last); return r;
            }
        }
        if (q != null && q.kind.equals("when") && w != null && !w.open && (timed || what(w.rest, lang).replaceAll("[\\s\\p{P}]", "").length() <= 3)) {          // the answer to 「什麼時候？」
            r.kind = w.past ? "past" : "set"; r.when = w; r.what = q.what; r.lang = q.lang; r.wake = q.wake;
            if (timed && !what(w.rest, lang).isEmpty()) { r.what = what(w.rest, lang); r.lang = lang; }
            return r;
        }
        // a bare length (「10 分鐘」) needs a word that is about waking and calling: 「告訴我十分鐘的故事」 is something else
        if (timed && w != null && !w.open && !question(s, w, lang) && (!w.bare || timer || p(en ? "remind|wake" : ja ? "起こ|リマイン|知らせ" : ko ? "깨워|알려" : "叫|提醒|喊|通知").matcher(s).find())) {
            r.kind = w.past ? "past" : "set"; r.when = w; r.what = what(w.rest, lang, r.wake);
            if (!en && !ja && !ko && w.every.isEmpty() && w.length > 0 && w.bare && s.substring(w.to).matches(".*(?:叫|提醒|通知|喊)我?[^，,。]{0,8}一次.*")) w.every = "s" + w.length / 1000;       // 「一小時提醒我一次」
            if (r.what.isEmpty() && POMODORO.matcher(s).find()) r.what = en ? "take a break" : ja ? "ひと休み" : ko ? "쉬는 시간" : "休息一下";
            return r;
        }
        if (w != null && !w.bare && w.length > 0 && w.every.isEmpty() && w.from == 0 && !en && !ja && !ko && implied(w.rest)) { r.kind = "set"; r.when = w; r.what = what(w.rest, lang); return r; }
        if ((w == null || w.open) && (en ? EN_ASKS : ja ? JA_ASKS : ko ? KO_ASKS : ZH_ASKS).matcher(s).find()) {
            r.kind = "when"; r.what = what(w == null ? text : w.rest, lang, r.wake);
            return r;
        }
        return null;
    }

    /** 「告訴我三點是什麼意思」, "tell me what you did at 3", 「3時の天気を教えて」: somebody wants to know something. Only for words that can mean both. */
    private static boolean question(String s, When w, String lang) {
        if (lang.equals("en")) return !s.matches(".*\\b(?:remind|wake|timer|alarm|reminder|forget|countdown|pomodoro)\\b.*") && what(w.rest, lang).matches("(?i)(?:what|why|how|who|which|where|if|whether)\\b.*|(?:an?|some|another|more|about|your)\\b.*");
        if (lang.equals("ja")) return !JA_ASKS.matcher(s).find() && p("を(?:教え|おしえ|言っ)|(?:何|なに|誰|どこ|なぜ|どう)").matcher(s).find();
        if (lang.equals("ko")) return !KO_ASKS.matcher(s).find() && p("(?<!고|에|때|뒤|후|면|마다|시|분|도|게|쯤|좀)\\s(?:알려|말해|불러)|(?:뭐|무슨|누구|어디|왜|어떻게|언제)").matcher(s).find();
        return !p("提醒|叫|喊|通知|鬧鐘|計時|倒數|定時|番茄鐘|忘").matcher(s).find() && p("什麼|為何|怎麼|誰|哪|多少|幾").matcher(s).find();
    }

    /** 「10 分鐘後關瓦斯」: nobody is asked, but what else could it mean? Not 「10 分鐘後見」, 「半小時後我要出門」. */
    private static boolean implied(String rest) {
        String s = S2T.convert(rest).replaceAll("[\\s，,。！!～~]", "");
        return s.length() >= 2 && s.length() <= 20 && !Pattern.compile("[我你妳他她牠?？嗎]|^(?:見|再|到|就|會|要|才|好|回|可以|還|應該|大概|如果|來|過來|安靜|跳|抱|睡|坐)|neuro|evil|tutel|聊|講話|說話", Pattern.CASE_INSENSITIVE).matcher(s).find();
    }

    /** The ones that are named: by their number in the list, by what is to be done, or by the time. */
    private static List<Item> chosen(String s, String text, String lang, List<Item> from) {
        List<Item> l = new ArrayList<Item>();
        if (ALL_OF_THEM.matcher(s).find()) return new ArrayList<Item>(from);
        Matcher m = p("第\\s*(\\d+|[一二三四五六七八九十]+)|^\\s*(\\d+|[一二三四五六七八九十])\\s*(?:號|個|番)?[。.！! ]*$|\\b(first|second|third|fourth|fifth|1st|2nd|3rd|4th|5th)\\b|(\\d+|[一二三四五])\\s*(?:つ目|番目|個目)|(\\d+|첫|두|세|네)\\s*번?째").matcher(s);
        if (m.find()) {
            int n = -1;
            for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) {
                String g = m.group(i);
                int k = java.util.Arrays.asList("first", "second", "third", "fourth", "fifth").indexOf(g);
                n = k >= 0 ? k + 1 : g.equals("첫") ? 1 : (int) When.number(g.replaceAll("(?:st|nd|rd|th)$", ""));
            }
            if (n >= 1 && n <= from.size()) { l.add(from.get(n - 1)); return l; }
        }
        if (p("最後|\\blast\\b|最後|마지막").matcher(s).find() && !from.isEmpty()) { l.add(from.get(from.size() - 1)); return l; }
        String said = what(s.replaceAll("取消|刪掉|刪除|移除|停止|關掉|不用|不要|別|那個|\\b(?:cancel|delete|remove|stop|the|my|about)\\b|キャンセル|消して|취소|지워", " "), lang);
        int most = 0;
        for (Item i : from) {
            int n = i.about(said);
            if (n > most) { most = n; l.clear(); }
            if (n > 0 && n == most) l.add(i);
        }
        if (l.isEmpty()) {
            When w = When.find(text, lang, now(), true, false);
            if (w != null && w.due > 0) for (Item i : from) if (Math.abs((i.due - w.due) % (12 * 3600000L)) < 60000) l.add(i);
        }
        return l.size() == 1 ? l : new ArrayList<Item>();
    }

    // ------------------------------------------------------------ what is to be done

    private static final String ZH_PLEASE = "(?:請|麻煩|拜託|(?:可不可以|能不能|可以|能|要)(?:請|麻煩)?)?(?:你們?|妳們?)?(?:可不可以|能不能|可以|能|要)?(?:記得|到時候?|然後)?(?:請)?(?:幫我|幫忙|記得)?(?:再|都|就)?";
    static final Pattern NAME_FIRST = Pattern.compile("^(?:hey|hi|hello|ok|okay|yo|tell|ask|have|嗨|嘿|欸|誒|喂|哈囉|好|叫|請|讓|要|ねえ|ねぇ|야)?[\\s,，、!！]*(?:neuro|nwero|evil|tutel|turtle|艾薇|烏龜|小龜|ニューロ|ネウロ|イーブル|イビル|カメ|뉴로|이블|거북이?|guys|girls|everyone)(?:ちゃん|さん|醬|아|야)?(?:[\\s,，、:：!！~～]+(?:to\\b)?|(?=[\\u4e00-\\u9fff])(?![的跟和是在會有與]))", Pattern.CASE_INSENSITIVE);
    /** Where 「提醒我」 stands: whoever is named before it is the one who is asked. */
    static int asks(String s, String lang) { Matcher m = (lang.equals("en") ? EN_TIMED : lang.equals("ja") ? JA_TIMED : lang.equals("ko") ? KO_TIMED : ZH_TIMED).matcher(s); return m.find() ? m.start() : 0; }
    private static final Pattern[] ZH_CUT = {
        p(ZH_PLEASE + "(?:提醒(?:一下)?我?(?:一下|一聲|一次)?|叫醒我|(?:叫|喊|通知|告訴|戳|吵)(?:一下)?我(?:一下|一聲|一次)?|(?:跟|和|對)我(?:說|講)(?:一聲|一下)?|(?:設|定|調|開|來|弄)(?:定|個|一個|一下|好)*[\\s的]*(?:鬧鐘|提醒|計時器?|定時器?|倒數)|(?:倒計時|計時|倒數|定時)器?|鬧鐘|番茄鐘|(?:別|不要)讓我忘(?:記|了)?)"),
        p("^(?:(?:可不可以|能不能|可以|能|請|麻煩|拜託|幫我|幫忙|記得)(?:你們?|妳們?)?[\\s，,]*)+"),
        p("(?:就好|可以嗎|好嗎|好不好|行嗎|嗎|喔|哦|唷|啦|吧|嘛|呢|了|謝謝(?:你|妳)?|感謝|拜託|麻煩了|一次|時候|的時候|[\\s。！!～~？?，,、：:」』\"])+$"),
        p("^(?:說|(?:我們?)?要(?!不|是|求)|(?:我們?)?該|記得|的時候|時|的|都|[\\s。！!～~？?，,、：:「『\"])+")};
    private static final Pattern[] EN_CUT = {
        p("\\b(?:can|could|will|would) (?:you|u)\\b(?: please)?|\\b(?:please|pls|plz)\\b|\\bthank(?:s| you)\\b|\\bi (?:want|need) you to\\b|\\bi'd like you to\\b|\\bfor me\\b"),
        p("\\bremind me(?: again)?\\b|\\bwake me(?: up)?\\b|\\b(?:tell|ping|alert|notify|poke|nudge|call|buzz|warn|yell at|shout at) me\\b|\\blet me know\\b|\\bdon't let me forget\\b|\\b(?:set|start|make|create|put|add|give me|i need)\\b(?: me)?(?: up)?(?: an?| the| another)?\\s*(?:pomodoro )?(?:timer|alarm|reminder|countdown)\\b|\\b(?:an? |the )?(?:timer|alarm|reminder|count ?down|pomodoro)\\b"),
        p("^(?:[\\s,.:;!\"'-]|(?:to|that|about|for|of|when|and|at|on|in|it's time to|it is time to|i have to|i need to|i should|i must|i've got to|i gotta)\\b)+"),
        p("(?:[\\s,.:;!?\"-]|\\b(?:and|to|for|at|in|on|please|ok|okay|again|once)\\b)+$")};
    private static final Pattern[] JA_CUT = {
        p("(?:お願い(?:します|ね)?|頼む(?:ね)?|すみません)"),
        p("(?:だ?って|と(?=教|知|声|言|リ)|のを|ことを|(?:の)?よう(?:に)?|を|から|ために)?\\s*(?:リマインダー|リマインド|思い出させ|教え|おしえ|知らせ|声(?:を)?かけ|呼ん|言っ|起こし|アラーム|目覚まし|タイマー|計っ|測っ|はかっ|カウントダウン|ポモドーロ)(?:を|の)?\\s*(?:セット|設定|かけ|つけ|入れ|スタート|開始)?(?:て|で|し)*(?:ください|くれる|くれない|くれ|ほしい|欲しい|もらえる|もらっていい|おいて|ね|よ|な)*"),
        p("(?:だ?って|と|のを|ことを|を|ように|よう|の|ね|よ|から|[\\s。、！!？?〜~ー「」])+$"),
        p("^(?:[\\s、。,「」]|に|は|の(?!む|み|ん)|で|を|も(?!の|う))+")};
    private static final Pattern[] KO_CUT = {
        p("(?:좀|제발|부탁해요?|부탁)(?=[\\s.!?~]|$)"),
        p("(?:을|를)?\\s*(?:(?:알려|말해|불러|깨워|상기시켜)\\s?(?:줘요?|주라|줄래요?|주세요|줄 수 있어|달라고)?|(?:알람|알림|타이머|리마인더|리마인드|카운트다운|뽀모도로)(?:을|를|으로|로)?\\s*(?:맞춰|설정해|설정|켜|해|걸어|시작해|시작)?\\s?(?:줘요?|주세요|줄래)?)"),
        p("(?:[\\s.!?~,\"]|요(?=[\\s.!?~]*$))+$"),
        p("^(?:[\\s,.\"]|(?:에는|에|은|는|쯤)\\s)+")};

    /** The sentence without the time, the names and 「提醒我」: what is to be done. */
    static String what(String rest, String lang) {
        StringBuilder b = new StringBuilder(rest);
        cut(b, NAME_FIRST, lang);
        for (Pattern c : lang.equals("en") ? EN_CUT : lang.equals("ja") ? JA_CUT : lang.equals("ko") ? KO_CUT : ZH_CUT) cut(b, c, lang);
        String w = b.toString().replaceAll("\\s+", " ").trim();
        if (lang.equals("en")) { StringBuilder c = new StringBuilder(w); cut(c, EN_CUT[2], lang); cut(c, EN_CUT[3], lang); w = c.toString().trim(); }
        if (lang.equals("ko")) w = w.replaceAll("으라고$|라고$", "기").replaceAll("(ㄴ|는|한)?다고$", "$1다").replaceAll("(?:하|)는\\s?(?:거|것)$", "하기").replaceAll("\\s+", " ").trim();
        if (lang.equals("zh") && Pattern.compile("[\\u4e00-\\u9fff]").matcher(w).find()) w = w.replaceAll("(?<=[\\u4e00-\\u9fff，。]) (?=[\\u4e00-\\u9fff])", "");
        if (!Pattern.compile("[\\p{L}\\p{N}]").matcher(w).find()) w = "";
        return w.length() > 80 ? w.substring(0, 80) + "…" : w;
    }
    /** The same when somebody wants to be woken up: of 「我睡一下，叫我起床」 nothing is left. */
    private static String what(String rest, String lang, boolean wake) {
        String w = what(rest, lang);
        return wake && lang.equals("zh") && S2T.convert(w).replaceAll("起床|起來|叫醒|睡醒|醒來|睡覺|睡|醒|一下|一會兒?|等|午覺|補眠|休息|[我先小個去來要再會到了就想躺瞇，,。\\s]", "").isEmpty() ? "" : w;
    }
    private static void cut(StringBuilder b, Pattern p, String lang) {
        for (int from = 0; from <= b.length(); ) {
            Matcher m = p.matcher(When.plain(b.toString(), lang));
            if (!m.find(from)) return;
            if (m.end() == m.start()) { from = m.end() + 1; continue; }
            boolean edge = m.start() == 0 || m.end() == b.length();
            b.replace(m.start(), m.end(), edge ? "" : " ");
            from = m.start();
            if (edge && m.start() == 0 && p.pattern().startsWith("^")) return;
        }
    }

    // ------------------------------------------------------------ doing it

    /** The words for the gaps of a line ({x}: what is to be done, {t}: when) in this language. */
    private static String gap(Item i, String name, String lang, long length) {
        if (name.equals("t")) return When.said(i.due, i.every, length, now(), lang);
        return i.words(lang);
    }

    /** What the user typed, as far as it concerns reminders. {@code m}: who answers. The list is for the talk box. */
    static void command(Intent in, Mascot m) {
        Request r = in.remind;
        String set = Brain.base(m.getImageSet());
        forgetQuestion();
        if (r.kind.equals("set") || r.kind.equals("more")) {
            Item i = new Item();
            i.due = r.when.due; i.every = r.when.every; i.who = set;
            if (r.kind.equals("more")) { Item o = r.which.get(0); i.what = o.what; i.lang = o.lang; i.wake = o.wake; i.in.putAll(o.in); Cards.close(o); }
            else { i.what = r.what; i.lang = r.lang; i.wake = r.wake; i.translate(Ask.TASKS); }
            add(i);
            log.info("reminder: " + When.listed(i.due, i.every, now(), "en"));
            in.note = Lang.t("記下了", Lang.menu()) + " – " + label(i, Lang.menu());
            String cat = r.kind.equals("more") ? "remind.more" : i.what.isEmpty() ? i.wake ? "remind.set.wake" : "remind.set.none" : "remind.set", line = LineLibrary.pick(set, cat);
            if (line == null) line = LineLibrary.pick(set, "remind.set.none");
            final long length = r.when.length;
            if (line == null) return;
            String said = Lang.fill(set, line, (g, l) -> gap(i, g, l, length)), recorded = LineLibrary.pick(set, "remind.set.plain");
            Brain.answer(m, in, said, recorded == null ? said : recorded, false);
            return;
        }
        String cat;
        Item one = null;
        if (r.kind.equals("when")) { ask(r); cat = "remind.when"; }
        else if (r.kind.equals("past")) { r.kind = "when"; ask(r); cat = "remind.past"; }
        else if (r.kind.equals("list")) {
            List<Item> l = list();
            if (l.size() == 1) one = l.get(0);
            cat = l.isEmpty() ? "remind.list.empty" : one != null && !one.what.isEmpty() ? "remind.list.one" : "remind.list"; in.note = l.isEmpty() ? null : listed();
        }
        else if (r.kind.equals("which")) { ask(r); cat = "remind.which"; in.note = listed(); }
        else {
            if (r.which.isEmpty()) cat = "remind.list.empty";
            else {
                for (Item i : r.which) { synchronized (items) { items.remove(i); } Cards.close(i); }
                store(); changed();
                cat = r.all && r.which.size() > 1 ? "remind.cancel.all" : "remind.cancel";
                in.note = Lang.t("取消了", Lang.menu()) + " – " + (r.which.size() == 1 ? label(r.which.get(0), Lang.menu()) : "" + r.which.size());
            }
        }
        String line = LineLibrary.pick(set, cat);
        if (line == null) line = LineLibrary.pick(set, "reply.unknown");
        if (line == null) return;
        String said = one == null ? line : fill(set, line, one), recorded = said.equals(line) ? line : LineLibrary.pick(set, "remind.list");
        Brain.answer(m, in, said, recorded == null ? said : recorded, false);
    }

    /** 「過一會兒叫我」 in the menu of a mascot. */
    static void quick(int minutes, Mascot m) {
        Intent in = new Intent();
        in.text = ""; in.type = "remind"; in.source = "menu"; in.sure = true;
        if (m != null) in.who = Brain.base(m.getImageSet());
        in.remind = new Request();
        in.remind.kind = "set"; in.remind.lang = Lang.menu().startsWith("zh") ? "zh" : Lang.menu();
        in.remind.when = When.in(minutes * 60000L, now());
        Brain.order(in);
    }

    /** 「今天 下午 3:42　收衣服」 */
    static String label(Item i, String lang) { return When.listed(i.due, i.every, now(), lang) + "　" + (i.what.isEmpty() ? Lang.t(i.wake ? "叫你起床" : "時間到了", lang) : i.what); }
    private static String listed() {
        StringBuilder b = new StringBuilder();
        List<Item> l = list();
        for (int k = 0; k < l.size() && k < 12; k++) b.append(b.length() == 0 ? "" : "\n").append(k + 1).append(". ").append(label(l.get(k), Lang.menu()));
        if (l.size() > 12) b.append("\n…（").append(l.size()).append("）");
        return b.toString();
    }

    // ------------------------------------------------------------ when it is time

    /** The one who says it: whoever was asked, else somebody who can talk. */
    private static Mascot teller(Item i) {
        for (Mascot m : Brain.mascots()) if (i.who.equals(Brain.base(m.getImageSet())) && !Clones.isClone(m)) return m;
        Mascot g = Brain.greeter();
        if (g != null) return g;
        List<Mascot> all = Brain.mascots();
        return all.isEmpty() ? null : all.get(0);
    }

    /** One that has come up and was not taken notice of yet. */
    private static final class Shown { final Item i; final long at; long again, back = 0; int times = 1; boolean away; Shown(Item i, long at) { this.i = i; this.at = at; again = at; } }
    private static final List<Shown> shown = new ArrayList<Shown>();    // lock: itself

    private static long began = 0;
    /** Test hook: how long nobody has touched mouse and keyboard. */
    static volatile long mockIdle = -1;
    private static long idle() { return mockIdle >= 0 ? mockIdle : Desktop.idleMillis(); }

    /** Once a second. */
    static void tick(long real) {
        if (!loaded) return;
        long now = real + mockLater;
        if (began == 0) began = real;
        if (real - began < 6000 || Brain.mascots().isEmpty() && real - began < 60000) return;      // they have only just come
        List<Item> up = new ArrayList<Item>();
        synchronized (items) { for (Item i : items) if (i.due <= now) up.add(i); }
        long idle = idle();
        for (Item i : up) {
            boolean late = now - i.due > 120000;
            Item it = i;
            if (i.every.isEmpty()) { synchronized (items) { items.remove(i); } }
            else {
                it = new Item(i); it.line = i.line; it.words = i.words; it.voice = i.voice;
                synchronized (items) { i.due = When.next(i.due, i.every, now); i.line = null; i.voice = null; i.words = null; i.tried = 0; }
                if (late || i.every.startsWith("s") && idle > 10 * 60000L) continue;       // the next one will come; nobody is there to drink water now
            }
            if (NeuroCfg.on("Reminders")) fire(it, late, idle > 90000);
        }
        if (!up.isEmpty()) { store(); changed(); }
        List<Shown> now2 = new ArrayList<Shown>();
        synchronized (shown) { now2.addAll(shown); }
        for (Shown s : now2) {
            if (!Cards.open(s.i) || real - s.at > 12 * 3600000L) { synchronized (shown) { shown.remove(s); } continue; }
            boolean touched = idle >= 0 && idle < real - s.again;       // somebody has used the PC since it was said
            if (!touched) {
                if (s.times < (s.i.wake ? 10 : 3) && real - s.again > minute) { s.times++; s.again = real; s.away = true; say(s.i, false); }
            } else if (s.away && real - s.at > 3 * minute) {                // back after a while: once more, unless the card is clicked straight away
                if (s.back == 0) s.back = real;
                else if (real - s.back > 4000) { synchronized (shown) { shown.remove(s); } say(s.i, true); }
            } else synchronized (shown) { shown.remove(s); }
        }
        ready(real, now);
    }

    private static void fire(Item i, boolean late, boolean away) {
        last = i; lastAt = now();
        told.add((late ? "late " : "") + i.who + ": " + i.what);
        log.info("reminder comes up" + (late ? " (late)" : ""));
        Shown s = new Shown(i, System.currentTimeMillis());
        s.away = away;
        synchronized (shown) { shown.add(s); }
        Cards.show(i, late);
        say(i, late);
    }

    private static final java.util.concurrent.ExecutorService teller = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "NeuroRemind"); t.setDaemon(true); return t; });

    /** She runs to the mouse and says it, one after the other when there are several. Also when it should be quiet: this was asked for. */
    private static void say(final Item i, final boolean missed) {
        teller.submit(() -> {
            try {
                final Mascot m = teller(i);
                if (m == null) return;
                String set = Brain.base(m.getImageSet());
                Brain.go(m, "ChaseMouse");
                if (NeuroCfg.on("RemindSound")) AudioOut.playWavBytes(Reminders.class, AudioOut.chimeWav());
                long end = System.currentTimeMillis() + 7000;           // it can hang on a wall or be far away: it says it on the way then
                while (System.currentTimeMillis() < end && !near(m)) Thread.sleep(100);
                Thread.sleep(500);
                end = System.currentTimeMillis() + 4000;
                while (System.currentTimeMillis() < end && !Brain.takeFloor(m)) Thread.sleep(100);        // whoever is talking finishes the sentence
                boolean plain = i.what.isEmpty();
                String cat = missed ? plain ? "remind.missed.none" : "remind.missed" : i.wake ? plain ? "remind.wake" : "remind.due" : plain ? "remind.due.none" : "remind.due";
                String line = null;
                if (!missed && i.line != null && set.equals(i.who)) line = i.line;
                if (line == null) { line = LineLibrary.pick(set, cat); if (line == null) line = LineLibrary.pick(set, "remind.due.none"); if (line != null) line = fill(set, line, i); }
                if (line == null) line = i.words("zh-TW");
                if (i.voice != null && Lang.spoken(set, line).equals(i.words)) { LiveVoice.keep(set, i.words, i.voice); i.line = null; i.voice = null; }      // once: other words the next time
                else if (LiveVoice.ready() && !plain) LiveVoice.prepare(set, line, true, 0, 8000);
                String recorded = plain ? line : LineLibrary.pick(set, "remind.due.plain");
                Brain.say(m, line, recorded == null ? line : recorded, true);
                Brain.life(m).nextChat = Math.max(Brain.life(m).nextChat, System.currentTimeMillis() + 20000);
                long rest = Brain.life(m).talkUntil + 700;
                while (System.currentTimeMillis() < rest) Thread.sleep(100);
            } catch (Throwable t) { log.log(Level.WARNING, "reminder", t); }
        });
    }
    private static String fill(String set, String line, Item i) { return Lang.fill(set, line, (g, l) -> gap(i, g, l, 0)); }

    static boolean near(Mascot m) {
        Point c = Brain.cursorNow(), a = m.getAnchor();
        return c == null || Math.abs(c.x - a.x) < 170 && Math.abs(c.y - a.y) < 260 || !Brain.behaviorName(m).equals("ChaseMouse") && Brain.onFloor(m) && !Errand.pending(m);
    }

    /** A little before: the voice for it is made, so that it comes at once. */
    private static void ready(long real, long now) {
        if (!LiveVoice.wanted()) return;
        Item next = null;
        synchronized (items) { for (Item i : items) if (i.voice == null && !i.what.isEmpty() && i.due - now < 600000 && real - i.tried > 45000) { next = i; break; } }
        if (next == null || "Tuteling".equals(next.who)) return;
        if (!LiveVoice.ready()) { if (next.due - now < 180000 && !Brain.gameMode()) LiveVoice.warmUp(); return; }
        final Item i = next;
        i.tried = real;
        teller.submit(() -> {
            try {
                Mascot m = teller(i);
                String set = m == null ? i.who : Brain.base(m.getImageSet());
                if ("Tuteling".equals(set)) return;
                String line = LineLibrary.pick(set, "remind.due");
                if (line == null) return;
                line = fill(set, line, i);
                if (LiveVoice.prepare(set, line, true, 0, 20000)) { i.words = Lang.spoken(set, line); i.voice = LiveVoice.of(set, line); i.line = line; i.who = set; }
            } catch (Throwable t) { log.log(Level.FINE, "voice for a reminder", t); }
        });
    }

    // ------------------------------------------------------------ the cards in the corner

    /** One card for each that has come up; it stays until it is clicked. */
    private static final class Cards {
        private static final Map<Item, Toast> all = Collections.synchronizedMap(new java.util.IdentityHashMap<Item, Toast>());
        private static final Set<Item> marks = Collections.newSetFromMap(Collections.synchronizedMap(new java.util.IdentityHashMap<Item, Boolean>()));

        static boolean open(Item i) { return noCards ? marks.contains(i) : marks.contains(i); }
        static void close(Item i) { marks.remove(i); Toast t = all.remove(i); if (t != null) t.shut(); }

        static void show(final Item i, boolean late) {
            marks.add(i);
            if (noCards) return;
            String face = "Eviling".equals(i.who) ? "avatar_evil_wink" : "avatar_neuro_chick", lang = Lang.menu();
            String text = i.what.isEmpty() ? Lang.t(i.wake ? "叫你起床" : "你叫我這時候叫你", lang) : i.what;
            String when = (late ? Lang.t("原本是", lang) + Words.colon(lang) : "") + When.listed(i.due, "", now(), lang);
            final boolean again = !i.every.isEmpty();
            all.put(i, Toast.card(face, late ? "時間過了，你剛剛不在" : "時間到了", text, when, NeuroSettings.ACCENT, new String[]{"知道了", again ? "不用再叫了" : "5 分鐘後再叫我"}, k -> {
                close(i);
                if (k != 1) return;
                if (again) { for (Item o : list()) if (o.every.equals(i.every) && o.what.equals(i.what) && o.who.equals(i.who)) remove(o); return; }
                Item o = new Item(i);
                o.due = now() + 5 * 60000L;
                add(o);
            }));
        }
    }
    /** Test hook: clicks the button of the newest card. */
    static void clickLast() { Item i = last; if (i != null) Cards.close(i); }
    static boolean cardOpen() { Item i = last; return i != null && Cards.open(i); }
}
