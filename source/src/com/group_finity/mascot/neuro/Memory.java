package com.group_finity.mascot.neuro;

import com.group_finity.mascot.Mascot;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What they know about the user: name, birthday, likes and dislikes, and what they were told to remember. Kept in conf/memory.txt, nowhere else; it can be read, changed and deleted there and in the settings.
 * Only sentences that say so plainly are understood (「我叫小明」, 「我喜歡拉麵」, 「記住鑰匙在抽屜裡」), by rules: the small model would remember things nobody has said.
 */
final class Memory {
    private static final Logger log = Logger.getLogger(Memory.class.getName());
    static final String NAME = "name", BIRTHDAY = "birthday", LIKE = "like", DISLIKE = "dislike", NOTE = "note";

    static final class Fact extends Words {
        /** One of the five above. The birthday is "03-14". */
        String kind = NOTE;
        long since = System.currentTimeMillis();
        /** Not in the file: when she talked about it by herself. */
        long told = 0;
    }

    private static final List<Fact> facts = new ArrayList<Fact>();     // lock: itself; in the order they were told
    private static final Random rnd = new Random();

    private Memory() {}

    static List<Fact> all() { synchronized (facts) { return new ArrayList<Fact>(facts); } }
    static List<Fact> all(String kind) { List<Fact> l = new ArrayList<Fact>(); for (Fact f : all()) if (f.kind.equals(kind)) l.add(f); return l; }
    private static Fact one(String kind) { List<Fact> l = all(kind); return l.isEmpty() ? null : l.get(l.size() - 1); }
    /** What the user wants to be called; null when unknown. */
    static String name() { Fact f = NeuroCfg.on("Memory") ? one(NAME) : null; return f == null ? null : f.what; }

    // ------------------------------------------------------------ kept in a file

    static File file() { return new File("./conf/memory.txt"); }
    private static final String HEAD = "# 牠們記得的事，只存在這個檔案裡。種類（name 名字、birthday 生日、like 喜歡、dislike 不喜歡、note 要記住的事）、內容、語言、哪天說的、翻譯，中間用 Tab 隔開。想刪哪一行就刪哪一行（先關掉桌寵）。\n"
        + "# What they remember, kept in this file only. Kind, words, language, day, translations; divided by tabs. Delete any line you like (close the pet first).\n";

    static void load() {
        List<Fact> l = new ArrayList<Fact>();
        File file = file();
        if (file.isFile()) try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String s;
            while ((s = r.readLine()) != null) {
                if (s.startsWith("\uFEFF")) s = s.substring(1);
                String[] p = s.split("\t", -1);
                if (s.startsWith("#") || p.length < 2 || !p[0].trim().matches("name|birthday|like|dislike|note") || p[1].trim().isEmpty()) continue;
                Fact f = new Fact();
                f.kind = p[0].trim(); f.what = p[1].trim();
                if (f.kind.equals(BIRTHDAY) && !f.what.matches("(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\\d|3[01])")) continue;
                f.lang = p.length > 2 && p[2].trim().matches("zh|en|ja|ko") ? p[2].trim() : Lang.typed(f.what);
                if (p.length > 3) try { f.since = new SimpleDateFormat("yyyy-MM-dd").parse(p[3].trim()).getTime(); } catch (Exception e) { }
                if (p.length > 4) f.others(p[4]);
                l.add(f);
            }
        } catch (Throwable t) { log.log(Level.WARNING, "memory", t); }
        synchronized (facts) { facts.clear(); facts.addAll(l); }
    }

    private static void store() {
        try {
            File f = file();
            List<Fact> l = all();
            if (l.isEmpty()) { java.nio.file.Files.deleteIfExists(f.toPath()); return; }        // everything forgotten: nothing is left lying about
            StringBuilder b = new StringBuilder(HEAD);
            SimpleDateFormat d = new SimpleDateFormat("yyyy-MM-dd");
            for (Fact x : l) b.append(x.kind).append('\t').append(Words.flat(x.what)).append('\t').append(x.lang).append('\t').append(d.format(new Date(x.since))).append('\t').append(x.others()).append('\n');
            File n = new File(f.getPath() + ".new");
            java.nio.file.Files.write(n.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
            java.nio.file.Files.move(n.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable t) { log.log(Level.WARNING, "memory", t); }
    }

    /** For an open settings page. */
    static volatile Runnable watcher = null;
    private static void changed() { store(); Runnable r = watcher; if (r != null) try { r.run(); } catch (Throwable t) { } }

    static void forget(Fact f) { synchronized (facts) { facts.remove(f); } changed(); }
    static void forgetAll() { synchronized (facts) { facts.clear(); } changed(); }

    /** False when it was known already. A new name takes the place of the old one; what is liked is no longer disliked. */
    static boolean learn(Fact f) {
        synchronized (facts) {
            for (java.util.Iterator<Fact> i = facts.iterator(); i.hasNext(); ) {
                Fact o = i.next();
                boolean words = plain(o.what).equals(plain(f.what));
                if (o.kind.equals(f.kind) && words) return false;
                if (o.kind.equals(f.kind) && (f.kind.equals(NAME) || f.kind.equals(BIRTHDAY)) || words && (o.kind.equals(LIKE) && f.kind.equals(DISLIKE) || o.kind.equals(DISLIKE) && f.kind.equals(LIKE))) i.remove();
            }
            facts.add(f);
            while (facts.size() > 300) facts.remove(0);
        }
        changed();
        return true;
    }
    private static String plain(String s) { return S2T.convert(s).toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s\\p{P}]", ""); }

    // ------------------------------------------------------------ what was said

    static final class Request {
        /** learn; tell (which, about: name, birthday, like, dislike, note, all); forget (which); ask (really everything?); keep (no, not everything); secret */
        String kind, about = "all";
        List<Fact> which = new ArrayList<Fact>();
    }

    /** The ways to say it in one language; the words that matter are in the groups x, y and z. */
    private static final class Rules {
        final Pattern question, forgetAll, forget, unname, askAll, askName, askBirthday, askLike, askDislike, askNote, note, name, birthday, like, favourite, dislike, allergy, tail;
        Rules(String... r) {
            Pattern[] p = new Pattern[r.length];
            for (int i = 0; i < r.length; i++) p[i] = Pattern.compile(r[i]);
            question = p[0]; forgetAll = p[1]; forget = p[2]; unname = p[3]; askAll = p[4]; askName = p[5]; askBirthday = p[6]; askLike = p[7]; askDislike = p[8]; askNote = p[9];
            note = p[10]; name = p[11]; birthday = p[12]; like = p[13]; favourite = p[14]; dislike = p[15]; allergy = p[16]; tail = p[17];
        }
    }
    private static final Map<String, Rules> RULES = new HashMap<String, Rules>();
    static {
        String before = "^(?:其實|對了|跟你們?說|告訴你們?|欸|嗯+|喔|因為|可是|但是?|而且|還有|然後|而|那|[，,\\s])*", very = "(?:最|很|超級?|真的|真|好|也|比較|蠻|滿|挺|特別|非常|還是|還|其實|一直|都|就|有點|平常|平時|從小就?|是|只|更|又)*", they = "(?:你們?|妳們?|牠們)";
        RULES.put("zh", new Rules(
            "[?？]|嗎|什麼|啥|誰|哪|為何|怎麼|多少|是不是|會不會|有沒有|能不能|可不可以|(?<!那|這)呢[。！!～~\\s]*$",
            "(?<!我)(?<!我又|我都|我也|我會)(?:忘記|忘掉|忘了|忘光|刪掉|刪除|清掉|清除|清空)(?:.{0,6})(?:關於我|我的?(?:所有|全部|一切|每件)|所有(?:的?事|記憶|關於)|全部|一切|我(?:跟你們?)?說過的|你們?的記憶)|(?:關於我的|我的一切|所有的?事|(?<!我)(?:全部|通通))(?:.{0,6})(?:忘記|忘掉|忘了|忘光|刪掉|刪除)|(?:清空|清除|刪除|刪掉)(?:你們?的?|妳們?的?)?記憶",
            "^(?:請|" + they + "|可以|可不可以|能不能|幫我|那就|就|快)*(?:把(?<y>.+?)(?:給)?(?:忘記|忘掉|忘了|刪掉|刪除)|(?:忘記|忘掉|忘了|刪掉|不用記得?|不要記得?|別記得?)(?!我[吧。！!\\s]*$)(?<x>.+))",
            "(?:不要|別|不准|不用)再?叫我(?!起|去|來|做|吃|喝|睡|買)(?<x>.+)",
            they + "(?:還)?(?:都)?(?:記得|知道|了解|曉得)(?:關於)?我(?:的)?(?:什麼|哪些|多少|些什麼|事)|" + they + "對我(?:的)?(?:有)?(?:多)?(?:了解|認識|知道|印象)|" + they + "(?:還)?(?:都)?記得(?:什麼|哪些|我[嗎吧?？]|我是誰)|" + they + "(?:有)?記住(?:了)?(?:什麼|哪些)",
            "我(?:的名字)?(?:是)?叫(?:做)?(?:什麼|啥)|我的名字(?:是)?(?:什麼|啥|[嗎?？])|(?:知道|記得)我(?:的名字|叫什麼|是誰)|^我是誰",
            "我的?生日(?:是)?(?:在)?(?:什麼時候|哪天|哪一天|幾月|幾號|何時|是哪)|(?:知道|記得)我的?生日",
            "我(?:最|都|平常)*(?:喜歡|愛)(?:吃|喝|玩|看|聽|做)?(?:的)?(?:什麼|啥|哪|(?:食物|東西|飲料|遊戲|音樂|電影|動物|顏色)是什麼)",
            "我(?:最|都)*(?:討厭|不喜歡|不愛|不吃|不喝)(?:吃|喝|玩|看|聽|做)?(?:的)?(?:什麼|啥|哪|(?:食物|東西)是什麼)",
            "我(?:的|把)?(?<x>.{1,12}?)(?:是)?(?:放|收|擺)?(?:在|到)(?:哪|什麼地方|何處)|我的(?<z>.{1,12}?)是(?:什麼|多少|幾|哪)|^" + they + "?(?:還)?記得(?<y>.{1,20}?)(?:嗎|吧|[?？])+\\s*$",
            "^(?:請|" + they + "|可以|可不可以|能不能|要|幫我|幫忙|給我|麻煩)*(?:記住|記好|記下來?|記一下|記著|(?<weak>記得|別忘記?了?|不要忘記?了?))[，,：:\\s]*(?<x>.+)",
            "(?:^|[，,。！!\\s])(?:(?:以後|之後|請|那|" + they + "|大家|都|就|可以|要|直接|記得|記住)*叫我(?!一[聲下個]|起|去|來|做|吃|喝|睡|買|看|幫|打|拿|快|別|不|要|先|回|出|等|閉|滾|怎|什|再|用|加|把|跟|對|給|在|寫|念|讀|洗|掃|開|關|交|帶|換|多|少|早|晚|過|上|下|進|走|跑|站|坐|停|聽|說|講|找|接|送|搬|背|練|學|的|了|嗎|吧)|我(?:的名字)?(?:就)?叫(?:做|作)?(?!你|妳|他|她|它|牠|了|過|不|什|啥|外|車|計|人|起|大家|救|一|兩|幾|到|的|u)|我的名字(?:就)?是|(?:大家|朋友們?|同學們?|別人|家人)都叫我)\\s*(?<x>[^，,。！!？?\\s][^，,。！!？?]{0,23})",
            "我的?生日|(?:號|日|天)(?:就)?(?:是)?我的?(?:生日|出生)|我.{2,12}(?:號|日)生日|我(?:是|在)?.{3,14}(?:生的|出生)",
            before + "我" + very + "(?:喜歡|喜愛|愛(?!你|妳|上)|熱愛)(?<x>.+)",
            before + "我" + very + "(?:喜歡|愛)(?:[吃喝玩看聽])?的(?!人)[^是，,。]{1,10}?(?:就)?是(?<x>.+)",
            before + "我" + very + "(?:討厭|不喜歡|不愛|痛恨|受不了|不吃|不喝|不敢吃)(?<x>.+)",
            "我(?:本人|自己|從小)?(?:就)?對.{1,14}過敏",
            "(?:就好了?|就可以了?|就行了?|好嗎|可以嗎|好不好|[喔哦唷啦吧呢嘛耶了呀啊的]|哈哈+|嘿嘿+|呵呵+|謝謝|[\\s。.！!～~：:」』\"]|，|,)+$"));
        String well = "^(?:(?:well|oh|and|but|also|actually|btw|by the way|you know|hey|because|cause|yes|yeah|so|honestly|fun fact)\\b|[,:\\s])*", adv = "(?:\\s+(?:really|also|just|do|absolutely|still|totally|truly|so|kinda|kind of|always|secretly|much|personally|very|quite|pretty|especially))*";
        RULES.put("en", new Rules(
            "\\?|^(?:do|does|did|are|is|can|could|would|will|what|who|where|when|why|how|which)\\b",
            "(?<!don't )(?<!i )\\b(?:forget|delete|erase|clear|wipe)\\b.{0,12}\\b(?:everything|all)\\b|(?<!don't )(?<!i )\\bforget about me\\b|\\b(?:clear|wipe|erase|delete) (?:your|the) memory\\b",
            "^(?:please |can you |could you |just |ok |okay |now )*(?:forget|delete|remove|don't remember|stop remembering|unlearn)\\s+(?:about |that |the fact that )?(?!it\\b|me\\b|this\\b|that\\b)(?<x>.+)",
            "\\b(?:don't|do not|stop|never|quit)\\s+(?:ever )?call(?:ing)? me\\s+(?<x>.+)",
            "\\bwhat (?:do|did|all do|else do) (?:you|u|you guys|you two|y'all) (?:still |already )?(?:remember|know) about me\\b|\\bwhat do you remember\\b|\\bdo you (?:still |even )?remember me\\b|\\bdo you know (?:who i am|anything about me)\\b|\\bwhat have i told you\\b|\\bhow well do you know me\\b",
            "\\bwhat(?:'s| is) my name\\b|^who am i\\b|\\b(?:know|remember) (?:my name|what my name is|what i'm called)\\b|\\bsay my name\\b",
            "\\bwhen(?:'s| is) my (?:birthday|bday)\\b|\\b(?:know|remember) (?:my birthday|when my birthday is)\\b",
            "\\bwhat (?:\\w+ )?do i (?:like|love|enjoy)\\b|\\bwhat(?:'s| is| are) my (?:favou?rite|fav)\\b|\\b(?:know|remember) what i (?:like|love)\\b",
            "\\bwhat (?:\\w+ )?(?:do i (?:hate|dislike|not like)|don't i (?:like|eat))\\b|\\b(?:know|remember) what i (?:hate|don't like|dislike)\\b",
            "\\bwhere(?:'s| is| are| did i (?:put|leave|park))(?: my| the)? (?<x>.{2,30})|\\bwhat(?:'s| is| are) my (?<z>.{2,30})|\\bdo you (?:still )?remember (?<y>.{2,40})",
            "^(?:please |can you |could you |just |also |hey |will you )*(?:remember|note|keep in mind|don't forget|memorize)(?: (?:this|that|down))*[:, ]+(?!(?:to|me|when|what|how|us|everything|anything|it|that|this|about|all)\\b)(?<x>.+)",
            "\\b(?:my name is|my name's|(?<!don't )(?<!not )(?<!never )(?<!stop )call me|i'm called|i am called|i go by|the name's|people call me|friends call me)\\s+(?!(?:back|later|when|if|at|in|on|tomorrow|tonight|today|again|now|after|before|an?|crazy|maybe|whatever|what|anytime|by|please|asap|soon|not|names|that|this|it|out|over|up)\\b)(?<x>[^,.!?]{1,30})",
            "\\bmy (?:birthday|bday|b-day)\\b|\\bi was born\\b",
            well + "i(?:'m| am)?" + adv + "\\s+(?:like|love|enjoy|adore|into|(?:a )?(?:big |huge )?fan of)\\s+(?<x>.+)",
            "\\bmy (?:most |all-time |absolute )?(?:favou?rite|fav|fave)\\s+[^,.!?]{1,24}?\\s+(?:is|are)\\s+(?<x>.+)",
            well + "i" + adv + "\\s+(?:hate|dislike|despise|detest|can't stand|cannot stand|can't eat|can't drink|(?:don't|do not)" + adv + "\\s+(?:like|eat|drink|enjoy))\\s+(?<x>.+)",
            "\\bi(?:'m| am)" + adv + "\\s+allergic to .+",
            "(?:\\s+(?:please|from now on|ok|okay|btw|thanks|thank you|though|a lot|so much|very much|too|as well|lol|haha|the most)|[\\s.!~:;\"')]|,)+$"));
        String me = "(?:私|俺|僕|ぼく|おれ|あたし|わたし|うち)";
        RULES.put("ja", new Rules(
            "[?？]|何|なに|誰|だれ|どこ|どう|いつ|どれ|の$|か$|かな$",
            "(?:全部|ぜんぶ|すべて|全て|" + me + "のこと)(?:を|は)?(?:全部|ぜんぶ|すべて)?(?:忘れて|消して)(?!は)|記憶(?:を|は)?(?:全部)?(?:消して|削除|消去)",
            "^(?<x>.+?)(?:っていう|という|って)?(?:の?こと)?(?:を|は)?(?:忘れて|消して)(?:いい|ください|ね|よ|くれる)*[。！!]*$",
            "(?<x>[^、。]{1,16}?)(?:って|と)(?:は)?(?:呼ばないで|呼ぶな|呼ぶの(?:は)?やめて)",
            me + "のこと(?:を|は|で)?(?:何|なに|どれ|どの|覚えて(?:る|いる|ます)|知って(?:る|いる|ます))|(?:何|なに)(?:を|か)?(?:覚えて|知って)(?:る|いる|ます)|" + me + "について",
            me + "の名前(?:は|を|って|が)?(?:何|なに|なん|覚えて|知って|わかる|分かる|[?？])|" + me + "は?(?:誰|だれ)",
            "誕生日(?:は|が|を|って)?(?:いつ|覚えて|知って|何日|[?？])",
            me + "(?:の|が)(?:一番|いちばん)?好きな.{1,8}?(?:は|って|を)?(?:何|なに|なん|[?？]|覚えて|知って)",
            me + "(?:の|が)(?:一番|いちばん)?(?:嫌い|きらい|苦手)な.{1,8}?(?:は|って|を)?(?:何|なに|なん|[?？]|覚えて|知って)",
            "^(?:" + me + "の)?(?<x>.{1,14}?)(?:は|って)?(?:どこ(?:だっけ|かな|だった|[?？]|にある|に置い|$))|^(?<y>.{1,20}?)(?:を|は|って)?覚えて(?:る|いる)[?？]",
            "^(?<x>.+?)(?:って|と|、|。|から|ってこと|を|のを)?\\s*(?:覚えて(?:おいて|いて)?|おぼえて(?:おいて|て)?|記憶して|忘れないで)(?:ね|よ|ください|くれる|ほしい)*[。！!]*$|^(?:覚えて(?:おいて|て)?|忘れないで)(?:ね)?[、：:。\\s]+(?<y>.+)",
            "(?:" + me + "の)?名前は(?<x>[^、。！!？?]{1,20}?)(?:です|だよ|だ|っていう|という|といいます|って言います)?(?:よ|ね)*[。！!]*$|^(?:" + me + "(?:は|のこと(?:は|を)?)[、\\s]*|これからは?|今度から)*(?<y>[^、。！!？?]{1,16}?)(?:って|と)(?:呼んで|よんで|いいます|言います|申します|いうよ|いうんだ|いう名前)",
            "誕生日|生まれ",
            "^(?:実は|あと|でも|それに|[、\\s])*(?:" + me + "(?:は|も|って|、)*[、\\s]*)?(?<x>[^、。！!？?]{1,20}?)(?:が|は|も)?(?:めっちゃ|とても|すごく|超|本当に|ほんとに|一番|いちばん|結構|けっこう|やっぱり)*(?:大好き|だいすき|好き|すき)(?:なんです|です|だよ|なんだ|だ|なの|よ|ね)*[。！!～〜]*$",
            "好きな[^は、。]{1,8}は(?<x>[^、。！!？?]{1,20}?)(?:です|だよ|だ|かな|なんだ|なの)*(?:よ|ね)*[。！!]*$",
            "^(?:実は|あと|でも|それに|[、\\s])*(?:" + me + "(?:は|も|って|、)*[、\\s]*)?(?<x>[^、。！!？?]{1,20}?)(?:が|は|も)?(?:めっちゃ|とても|すごく|超|本当に|ほんとに|一番|いちばん|ちょっと)*(?:大嫌い|だいきらい|嫌い|きらい|苦手|食べられない|飲めない)(?:なんです|です|だよ|なんだ|だ|なの|んだ|よ|ね)*[。！!]*$",
            ".{1,14}アレルギー(?:です|だ|がある|なんだ|持ち|なの)",
            "(?:です|だよ|だ|[\\s。.！!～〜~」\"]|、)+$"));
        String self = "(?:(?:나는|난|나|나도|저는|전|저도|내가|사실|그리고|근데|참)\\s*[,]?\\s*)", most = "(?:(?:정말|진짜|제일|너무|아주|엄청|되게|가장|많이|별로)\\s*)*";
        RULES.put("ko", new Rules(
            "[?？]|뭐|무엇|누구|어디|언제|어떻게|왜|니[.!]*$|까[.!]*$",
            "(?:다|전부|모두|모든\\s?걸|나에\\s?대해(?:서)?|나에\\s?대한\\s?거)\\s*(?:다\\s*|전부\\s*|모두\\s*)?(?:잊어|지워)|기억(?:을)?\\s?(?:다\\s?)?(?:지워|삭제)",
            "^(?<x>.+?)(?:다는\\s?거|는\\s?거|을|를|은|는)?\\s*(?:잊어|지워)(?!버렸|먹)(?:\\s?(?:줘|버려|요|주세요))*[.!~]*$",
            "(?<x>[^,.!?]{1,14}?)(?:이라고|라고)\\s*(?:부르지|불러\\s?주지|하지)\\s?마",
            "나(?:에)?\\s?대해(?:서)?\\s*(?:뭐|뭘|무엇|얼마나|기억|알)|(?:날|나|나를)\\s?기억\\s?(?:해|나|하)|(?:뭐|뭘)\\s?기억\\s?(?:해|하)",
            "내\\s?이름(?:이|은|을)?\\s*(?:뭐|뭔지|알아|기억|[?])|내가\\s?누구",
            "내\\s?생일(?:이|은|을)?\\s*(?:언제|알아|기억|며칠|[?])",
            "내가\\s?(?:뭐|뭘|무엇을|무얼)\\s?좋아|내가\\s?(?:제일\\s?|가장\\s?)?좋아하는\\s?.{1,6}?(?:이|가|은|는)?\\s?(?:뭐|뭔지|알아|기억|[?])",
            "내가\\s?(?:뭐|뭘|무엇을)\\s?싫어|내가\\s?(?:제일\\s?|가장\\s?)?싫어하는\\s?.{1,6}?(?:이|가|은|는)?\\s?(?:뭐|뭔지|알아|기억|[?])",
            "^(?:내\\s)?(?<x>.{1,14}?)(?:이|가|은|는)?\\s?어디(?:에|다)?\\s?(?:있|뒀|놨|두|놓)|^(?<y>.{1,20}?)(?:을|를|은|는)?\\s?기억(?:해|나|하니)[?？]",
            "^(?<x>.+?)(?:다고|라고|다는\\s?거|는\\s?거|고|를|을)?\\s*(?:기억해|외워|잊지\\s?마|까먹지\\s?마)(?:\\s?(?:줘|둬|놔|줘요|주세요|요))*[.!~]*$|^(?:기억해|잊지\\s?마)(?:\\s?(?:줘|둬))?[,:.\\s]+(?<y>.+)",
            "(?:내|제)\\s?이름은?\\s*(?<x>[^,.!?]{1,16}?)(?:이야|야|입니다|이에요|예요|이라고\\s?해|라고\\s?해|이다)[.!~]*$|^(?:(?:나를|날|나|저를|앞으로|그냥|이제|이제부터)\\s*)*(?<y>[^,.!?]{1,14}?)(?:이라고|라고)\\s*(?:불러|부르면)",
            "생일|태어",
            "^" + self + "*(?<x>[^,.!?]{1,20}?)(?:(?:을|를|도)?\\s*" + most + "(?:좋아해요?|좋아한다|좋아합니다|사랑해요?|좋아함)|(?:(?<![양볶놀랑팽숭북])이|가)?\\s*" + most + "좋아)[.!~]*$",
            "내가\\s?(?:제일\\s?|가장\\s?)?좋아하는\\s?[^은는,.]{1,8}(?:은|는)\\s*(?<x>[^,.!?]{1,20}?)(?:이야|야|입니다|이에요|예요)[.!~]*$",
            "^" + self + "*(?<x>[^,.!?]{1,20}?)(?:(?:을|를|은|는)?\\s*" + most + "(?:싫어해요?|싫어한다|싫어합니다|못\\s?먹어요?|안\\s?먹어요?|안\\s?좋아해요?)|(?:(?<![양볶놀랑팽숭북])이|가)?\\s*" + most + "싫어)[.!~]*$",
            ".{1,14}알레르기",
            "(?:[\\s.!~\"]|,)+$"));
    }

    /** What must not be kept in a plain file and said out loud. */
    private static final Pattern SECRET = Pattern.compile("密碼|密码|卡號|信用卡|提款卡|身[分份]證|帳號.{0,4}密|助記詞|私鑰|\\bpin\\b|password|passcode|credit card|card number|social security|\\bssn\\b|private key|seed phrase|パスワード|暗証番号|クレジットカード|マイナンバー|비밀번호|비번|카드\\s?번호|주민등록", Pattern.CASE_INSENSITIVE);
    private static final Pattern YES = Pattern.compile("^(?:對|是的?|好|嗯+|要|確定|沒錯|可以|忘[吧了掉]?|真的|全部|yes|yeah|yep|yup|sure|ok(?:ay)?|do it|please|really|forget it all|はい|うん|いいよ|お願い|そう|응+|네|예|그래|맞아|어)(?:[，,。.！!\\s啊喔吧的]|對|真的|全部|忘[吧了掉]?|please|do it|잊어)*$"),
        NO = Pattern.compile("^(?:不|別|沒|算了|才不|no\\b|nope|don't|never ?mind|cancel|stop|いや|いいえ|ううん|やめて|だめ|ダメ|아니|안\\s?돼|하지\\s?마)");
    private static volatile long askedUntil = 0;
    static void forgetQuestion() { askedUntil = 0; }

    private static String group(Matcher m, String text) {
        for (String g : new String[]{"x", "y", "z"}) try { if (m.group(g) != null) return text.substring(m.start(g), m.end(g)); } catch (IllegalArgumentException e) { }
        return "";
    }

    /** What the user says about himself or wants to know about that; null when it is something else. */
    static Request read(String raw) {
        if (raw == null || !NeuroCfg.on("Memory")) return null;
        String text = When.half(raw.trim()), lang = Lang.typed(text);
        if (text.isEmpty() || text.length() > 160) return null;
        text = Reminders.NAME_FIRST.matcher(text).replaceFirst("").trim();
        String s = When.plain(text, lang);
        Rules r = RULES.get(lang);
        if (r == null || s.isEmpty()) return null;
        Request q = new Request();
        if (System.currentTimeMillis() < askedUntil) {                 // 「真的要全部忘掉嗎？」
            if (NO.matcher(s).find()) { q.kind = "keep"; return q; }
            if (YES.matcher(s).find()) { q.kind = "forget"; q.about = "all"; q.which = all(); return q; }
        }
        boolean question = r.question.matcher(s).find();
        Matcher m;

        // forgetting
        if (r.forgetAll.matcher(s).find()) { q.kind = "ask"; return q; }
        if ((m = r.unname.matcher(s)).find()) {
            Fact n = one(NAME);
            if (n == null || Words.alike(n.what, group(m, text)) == 0) return null;
            q.kind = "forget"; q.about = NAME; q.which.add(n); return q;
        }
        if (!question && (m = r.forget.matcher(s)).find()) {
            String x = group(m, text), low = group(m, s);
            Fact f = low.matches(".*(?:名字|怎麼叫|\\bname\\b|名前|이름).*") ? one(NAME) : low.matches(".*(?:生日|\\bbirthday\\b|\\bbday\\b|誕生日|생일).*") ? one(BIRTHDAY) : null;
            if (f == null) f = search(x);
            if (f == null) return null;
            q.kind = "forget"; q.about = f.kind; q.which.add(f); return q;
        }

        // questions
        String about = r.askName.matcher(s).find() ? NAME : r.askBirthday.matcher(s).find() ? BIRTHDAY : r.askDislike.matcher(s).find() ? DISLIKE : r.askLike.matcher(s).find() ? LIKE : r.askAll.matcher(s).find() ? "all" : null;
        if (about != null) { q.kind = "tell"; q.about = about; q.which = about.equals("all") ? all() : all(about); return q; }
        if ((m = r.askNote.matcher(s)).find()) {
            Fact f = search(group(m, text));
            boolean where = s.matches(".*(?:在哪|放哪|到哪|什麼地方|\\bwhere\\b|どこ|어디).*") && s.matches(".*(?:我的|我把|\\bmy\\b|\\bdid i\\b|私の|俺の|僕の|내\\s).*") && Intent.setAt(s, 0, s.length()) == null;
            if (f == null && !where) return null;
            q.kind = "tell"; q.about = NOTE;
            if (f != null) q.which.add(f);
            return q;
        }
        if (question) return null;

        // something to remember
        String inner = null;
        if ((m = r.note.matcher(s)).find()) {
            inner = group(m, text);
            boolean weak = false;
            try { weak = m.group("weak") != null; } catch (IllegalArgumentException e) { }
            if (weak && !group(m, s).matches(".*(?:我|是|在|放|有|叫|生日|了).*")) return null;          // 「記得吃飯」 is said to them
        }
        if (SECRET.matcher(inner == null ? s.matches(".*(?:是|\\bis\\b|は|[은는]\\s).*") ? s : "" : inner).find()) { q.kind = "secret"; return q; }
        String t = inner == null ? text : r.tail.matcher(inner).replaceFirst("").trim();
        Fact f = fact(t, When.plain(t, lang), lang, r);
        if (f == null && inner != null && t.length() > 1) { f = new Fact(); f.kind = NOTE; f.what = t; }
        if (f == null) return null;
        String own = Lang.typed(f.what);
        f.lang = f.kind.equals(NAME) || f.kind.equals(BIRTHDAY) || own.equals("zh") && lang.equals("ja") || own.equals("en") && !f.what.matches("(?s).*[A-Za-z].*") ? lang : own;        // 「猫が好き」: no kana in 猫
        q.kind = "learn"; q.about = f.kind; q.which.add(f);
        return q;
    }

    /** A fact that somebody tells about themselves, or null. {@code s}: t, for looking things up. */
    private static Fact fact(String t, String s, String lang, Rules r) {
        Matcher m;
        Fact f = new Fact();
        if ((m = r.name.matcher(s)).find()) {
            f.kind = NAME;
            f.what = r.tail.matcher(group(m, t)).replaceFirst("").replaceAll("^[\\s「『\"'“]+|[\\s」』\"'”]+$", "");
            String x = When.plain(f.what, lang);
            boolean latin = x.matches("[\\x20-\\x7e]+");
            if (x.isEmpty() || (latin ? x.length() > 24 || x.split(" ").length > 3 : x.length() > 8) || x.matches(".*(?:你|妳|他|她|什麼|誰|名字|提醒|起床|過來|覚えて|呼んで|君|あなた).*") || latin && x.matches("(?:your|the|to|when|if|so|very|just|really)\\b.*")) return null;
            return f;
        }
        if (r.birthday.matcher(s).find()) {
            When w = When.find(t, lang, Reminders.now(), false, false);
            boolean today = s.matches(".*(?:今天|今日|오늘|\\btoday\\b).*");
            if (w == null || w.due <= 0 || !w.every.isEmpty() || w.length > 0 || !s.matches(".*(?:\\d\\s*/\\s*\\d|月|월|明天|後天|明日|あした|내일|모레|\\btomorrow\\b|\\b(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)|週|禮拜|星期|曜|요일|\\b(?:mon|tues|wednes|thurs|fri|satur|sun)day\\b).*")) {
                if (!today) return null;
                w = null;                                              // 「今天是我生日」
            }
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(w == null ? Reminders.now() : w.due);
            f.kind = BIRTHDAY;
            f.what = String.format("%02d-%02d", c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
            return f;
        }
        if (r.allergy.matcher(s).find()) { f.kind = NOTE; f.what = r.tail.matcher(t).replaceFirst(""); return f; }
        if ((m = r.favourite.matcher(s)).find()) return liked(f, LIKE, group(m, t), lang, r);
        if ((m = r.dislike.matcher(s)).find()) return liked(f, DISLIKE, group(m, t), lang, r);
        if ((m = r.like.matcher(s)).find()) return liked(f, LIKE, group(m, t), lang, r);
        return null;
    }

    private static final Map<String, Pattern> VAGUE = new HashMap<String, Pattern>();
    static {
        VAGUE.put("zh", Pattern.compile("你|妳|^(?:他|她|它|牠|這|那|的|上|人$|不|死|被|過|了|大家|一個|某)|以前|曾經|本來|如果"));
        VAGUE.put("en", Pattern.compile("\\b(?:you|your|yours|u|ya)\\b|^(?:it|this|that|them|him|her|how|when|what|these|those|to be|where|us|both|some|someone|somebody|one|everything|nothing|anything|being)\\b|\\bif\\b"));
        VAGUE.put("ja", Pattern.compile("君|きみ|あなた|お前|おまえ|(?:私|俺|僕|あたし)のこと|^(?:これ|それ|あれ|この|その|あの|みんな|これから|人|今日|やっぱ|大|だい)$|^(?:この|その|あの)|姉妹|二人|ふたり"));
        VAGUE.put("ko", Pattern.compile("너|널|네가|당신|너희|우리|^(?:이거|그거|저거|이게|그게|다|안|못|정말|진짜|너무|제일|별로|좀|나|난|나는)$"));
    }
    /** The mascots themselves (without 「牛肉」, which Intent takes for Neuro). */
    private static final Pattern THEM = Pattern.compile("neuro|nwero|evil|tutel|weuron|vedal|艾薇|妹妹|烏龜|小龜|ニューロ|ネウロ|イーブル|イビル|뉴로|이블");
    /** {@code kind}: LIKE or DISLIKE. Null for 「我喜歡你」 and the like: that is no fact to be kept. */
    private static Fact liked(Fact f, String kind, String x, String lang, Rules r) {
        x = x.split("(?i)[，,。！!；;]|但是|但|可是|因為|不過|只是|\\b(?:but|because|cuz|cause|though|when|if)\\b|けど|から")[0];
        x = r.tail.matcher(x).replaceFirst("").replaceAll("^[\\s「『\"'“]+|[\\s」』\"'”]+$", "");
        String p = When.plain(x, lang);
        if (p.isEmpty() || p.length() > (lang.equals("en") ? 50 : 24) || VAGUE.get(lang).matcher(p).find() || THEM.matcher(p).find()) return null;
        if (p.length() == 1 && p.charAt(0) < 0x250) return null;
        f.kind = kind; f.what = x;
        return f;
    }

    /** The fact these words are about; null when there is none. */
    private static Fact search(String words) {
        Fact best = null;
        int most = 0;
        for (Fact f : all()) {
            int n = f.kind.equals(BIRTHDAY) ? 0 : f.about(words);
            if (n > most) { most = n; best = f; }
        }
        return best;
    }

    // ------------------------------------------------------------ answering

    static String date(String mmdd, String lang) {
        int m = Integer.parseInt(mmdd.substring(0, 2)), d = Integer.parseInt(mmdd.substring(3));
        return lang.equals("en") ? When.EN_MO[m - 1] + " " + d : lang.equals("ja") ? m + "月" + d + "日" : lang.equals("ko") ? m + "월 " + d + "일" : m + " 月 " + d + " 日";
    }
    /** The words for the gap of a line. */
    static String words(Fact f, String lang) { return f.kind.equals(BIRTHDAY) ? date(f.what, lang) : f.kind.equals(NAME) ? Address.called(f.what, lang) : f.words(lang); }
    static String fill(String set, String line, Fact f) { return line == null ? null : Lang.fill(set, line, (g, l) -> words(f, l)); }

    static String kind(Fact f) { return f.kind.equals(NAME) ? "名字" : f.kind.equals(BIRTHDAY) ? "生日" : f.kind.equals(LIKE) ? "喜歡" : f.kind.equals(DISLIKE) ? "不喜歡" : "記住的事"; }
    /** 「喜歡：拉麵」, for the talk box. */
    static String label(Fact f, String lang) { return Lang.t(kind(f), lang) + Words.colon(lang) + (f.kind.equals(BIRTHDAY) ? date(f.what, lang) : f.what); }

    /** What the user typed, as far as it concerns this. {@code m}: who answers. */
    static void command(Intent in, Mascot m) {
        Request q = in.memo;
        String set = Brain.base(m.getImageSet()), menu = Lang.menu();
        forgetQuestion();
        Fact f = q.which.isEmpty() ? null : q.which.get(q.which.size() - 1);
        String cat, plain = null;
        if (q.kind.equals("learn")) {
            boolean fresh = learn(f);
            String as = f.kind.equals(NAME) ? Address.known(f.what) : null;
            if (as != null) NeuroCfg.setAndStore("Address", as);             // 「叫我老大」
            if (fresh && f.kind.matches("like|dislike")) { f.translate(Ask.LIKES); if (!f.in.isEmpty()) store(); }
            cat = fresh ? "mem." + f.kind : "mem.known"; plain = "mem.plain";
            in.note = Lang.t(fresh ? "記住了" : "已經記得", menu) + " – " + (f.kind.equals(NOTE) ? f.what : label(f, menu));
            log.info("memory: " + f.kind + (fresh ? "" : " (known)"));
        } else if (q.kind.equals("forget")) {
            if (q.which.isEmpty()) cat = "mem.all.empty";
            else if (q.about.equals("all")) { forgetAll(); f = null; cat = "mem.forget.all"; in.note = Lang.t("全部忘掉了，檔案也刪了。", menu); }
            else { forget(f); cat = "mem.forget"; in.note = Lang.t("忘掉了", menu) + " – " + label(f, menu); }
        } else if (q.kind.equals("ask")) {
            f = null;
            if (all().isEmpty()) cat = "mem.all.empty";
            else { askedUntil = System.currentTimeMillis() + 90000; cat = "mem.forget.ask"; in.note = listed(all(), menu); }
        } else if (q.kind.equals("keep")) cat = "mem.keep";
        else if (q.kind.equals("secret")) cat = "mem.secret";
        else if (f == null) cat = q.about.equals("all") ? "mem.all.empty" : "mem.no";
        else if (q.about.equals("all") && q.which.size() > 1) { f = null; cat = "mem.all"; in.note = listed(q.which, menu); }
        else {
            if (q.which.size() > 1) { f = q.which.get(rnd.nextInt(q.which.size())); in.note = listed(q.which, menu); }
            cat = "mem.tell." + f.kind; plain = "mem.tell.plain";
        }
        String line = LineLibrary.pick(set, cat);
        if (line == null) line = LineLibrary.pick(set, "reply.chat");
        if (line == null) line = LineLibrary.pick(set, "reply.unknown");
        if (line == null) return;
        String said = f == null ? line : fill(set, line, f), recorded = said.equals(line) || plain == null ? line : LineLibrary.pick(set, plain);
        Brain.answer(m, in, said, recorded == null ? said : recorded, false);
    }
    private static String listed(List<Fact> l, String lang) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size() && i < 20; i++) b.append(i == 0 ? "" : "\n").append("・").append(label(l.get(i), lang));
        if (l.size() > 20) b.append("\n…（").append(l.size()).append("）");
        return b.toString();
    }

    // ------------------------------------------------------------ by themselves

    /** The birthday is today (29 February: the 28th in other years). */
    static boolean birthday(Calendar c) {
        int[] own = Party.set();                                       // what stands in the settings counts more
        Fact f = own == null && NeuroCfg.on("Memory") ? one(BIRTHDAY) : null;
        if (own == null && f == null) return false;
        String day = own != null ? String.format("%02d-%02d", own[1], own[2]) : f.what;
        if (day.equals("02-29") && c.getActualMaximum(Calendar.DAY_OF_YEAR) == 365) day = "02-28";
        return day.equals(String.format("%02d-%02d", c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)));
    }

    static boolean likes() { if (NeuroCfg.on("Memory")) for (Fact f : all()) if (f.kind.matches("like|dislike")) return true; return false; }
    /** A line about something the user likes or not, or null. Not twice within three days; never a note: that could be meant for nobody else's ears. */
    static String think(String set) {
        if (!NeuroCfg.on("Memory")) return null;
        long now = System.currentTimeMillis();
        List<Fact> l = new ArrayList<Fact>();
        for (Fact f : all()) if (f.kind.matches("like|dislike") && now - f.told > 3 * 86400000L && now - f.since > 3600000L) l.add(f);
        if (l.isEmpty()) return null;
        Fact f = l.get(rnd.nextInt(l.size()));
        String line = LineLibrary.pick(set, "mem.think." + f.kind);
        if (line == null) return null;
        f.told = now;
        return fill(set, line, f);
    }

    /** A greeting with the name of the user ("welcome", "morning", "night", "birthday"), or null. */
    static String greeting(String set, String cat) {
        final String n = name();
        String line = n == null ? null : LineLibrary.pick(set, "mem.hi." + cat);
        return line == null ? null : Lang.fill(set, line, (g, l) -> n);
    }
}
