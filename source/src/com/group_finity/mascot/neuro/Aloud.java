package com.group_finity.mascot.neuro;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Numbers and times as they are read aloud: "in 30 minutes (2:30 PM)" -> "in thirty minutes (two thirty P M)", 「下午 2:30」 -> 「下午兩點半」.
 * The voice reads every number in Chinese, also in an English sentence, and stops at the ":" of a time. Only for the voice; the text stays as it is.
 */
final class Aloud {
    private Aloud() {}

    private static final String[] ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" "),
        TENS = "- - twenty thirty forty fifty sixty seventy eighty ninety".split(" "), BIG = {"", " thousand", " million", " billion"};
    private static final String MONTHS = "(January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sept?|Oct|Nov|Dec)";
    private static final Pattern NUMBER = Pattern.compile("\\d"), CLAUSE = Pattern.compile("[，。！？!?;；、\\n（）()]|(?<!\\d)[,.:：]|[,.:：](?!\\d)");

    /** Every part of the sentence in the language it is written in. */
    static String words(String text) {
        if (text == null) return null;
        String s = digits(text);
        if (!NUMBER.matcher(s).find()) return text;
        s = each(s, "(?<=\\d)\\s*([AaPp])\\.\\s?[Mm]\\b(?:\\.(?!\\s+[A-Z]|\\s*$))?", m -> " " + m.group(1).toUpperCase(Locale.ROOT) + "M");      // 7 p.m.
        s = s.replaceAll("(?i)(?<![\\d.])7-(?:11|eleven)(?!\\d)", "Seven Eleven");
        boolean chinese = zh(s);
        StringBuilder b = new StringBuilder();
        Matcher m = CLAUSE.matcher(s);
        int at = 0;
        while (at < s.length()) {
            int end = m.find(at) ? m.end() : s.length();
            String part = s.substring(at, end);
            b.append(!NUMBER.matcher(part).find() ? part : zh(part) || chinese && !part.matches("(?s).*[A-Za-z]{2}.*") ? chinese(part) : english(part));
            at = end;
        }
        return b.toString();
    }
    private static boolean zh(String s) { return Pattern.compile("[\\u4e00-\\u9fff]").matcher(s).find(); }
    private static String digits(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) b.append(c >= '\uff10' && c <= '\uff19' ? (char) (c - 0xfee0) : c);
        return b.toString();
    }

    private interface Say { String of(Matcher m); }
    private static String each(String s, String pattern, Say say) {
        Matcher m = Pattern.compile(pattern).matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) m.appendReplacement(b, Matcher.quoteReplacement(say.of(m)));
        return m.appendTail(b).toString();
    }

    // ------------------------------------------------------------ English

    static String english(String s) {
        s = each(s, "(?<![\\d-])(?:\\d{2,4}-\\d{3,4}-\\d{3,4}|\\d{3}-\\d{4})(?![\\d-])", m -> spell(m.group().replace("-", "")));
        s = each(s, "(?<![\\d.,$])\\d{1,3}(?:,\\d{3}){1,3}(?![\\d,])(?!\\.\\d)", m -> cardinal(Long.parseLong(m.group().replace(",", ""))));
        s = s.replaceAll("(?<=\\d),(?=\\d{3}(?!\\d))", "");
        s = each(s, "(?<![\\d:.])(\\d{1,2}):([0-5]\\d)(?::[0-5]\\d)?(?:\\s*([AaPp])[Mm]\\b)?", m -> {
            int h = Integer.parseInt(m.group(1)), min = Integer.parseInt(m.group(2));
            String half = m.group(3) == null ? "" : " " + m.group(3).toUpperCase(Locale.ROOT) + " M";
            return cardinal(h) + (min == 0 ? half.isEmpty() ? h > 0 && h < 13 ? " o'clock" : " hundred" : "" : min < 10 ? " oh " + ONES[min] : " " + cardinal(min)) + half;
        });
        s = each(s, "(?<!\\d)(\\d{1,2})\\s*([AaPp])[Mm]\\b", m -> cardinal(Long.parseLong(m.group(1))) + " " + m.group(2).toUpperCase(Locale.ROOT) + " M");
        s = each(s, "\\b" + MONTHS + "\\.? (\\d{1,2})(?:st|nd|rd|th)?\\b(?!\\s?%)", m -> m.group(1) + " " + ordinal(Integer.parseInt(m.group(2))));
        s = each(s, "(?<!\\d)(\\d{1,9})(?:st|nd|rd|th)\\b", m -> ordinal(Integer.parseInt(m.group(1))));
        s = each(s, "\\$(\\d{1,12})(?:\\.(\\d\\d))?(?![\\d.]\\d)", m -> {
            long d = Long.parseLong(m.group(1)), c = m.group(2) == null ? 0 : Long.parseLong(m.group(2));
            return cardinal(d) + (d == 1 ? " dollar" : " dollars") + (c == 0 ? "" : " and " + cardinal(c) + (c == 1 ? " cent" : " cents"));
        });
        s = each(s, "(?<=\\d)\\s?[-\u2013~\uff5e]\\s?(?=\\d)", m -> " to ");
        s = each(s, "(?<![\\w.])-(?=\\d)", m -> "minus ");
        s = each(s, "(?<=\\d)\\s?%", m -> " percent");
        s = each(s, "(?<=\\d)\\s?\u00b0\\s?([CF])?\\b", m -> " degrees");
        s = each(s, "(?<=[A-Za-z])(?=\\d)|(?<=\\d)(?=[A-Za-z])", m -> " ");      // 4K, GTA5
        s = each(s, "\\d+(?:\\.\\d+)+", m -> {                                        // 3.14, version 1.20.1
            String[] p = m.group().split("\\.");
            StringBuilder b = new StringBuilder(number(p[0]));
            for (int i = 1; i < p.length; i++) b.append(" point ").append(p.length == 2 ? spell(p[i]) : number(p[i]));
            return b.toString();
        });
        return each(s, "\\d+", m -> number(m.group()));
    }

    /** As a year when it looks like one, one by one when it is long or begins with 0. */
    private static String number(String d) {
        if (d.length() > 12 || d.length() > 1 && d.startsWith("0")) return spell(d);
        long n = Long.parseLong(d);
        if (d.length() != 4 || n % 1000 < 10 || n % 100 == 0 && n % 1000 == 0) return cardinal(n);
        long a = n / 100, b = n % 100;                                 // 2025: twenty twenty-five, 3060: thirty sixty, 1900: nineteen hundred
        return cardinal(a) + (b == 0 ? " hundred" : b < 10 ? " oh " + ONES[(int) b] : " " + cardinal(b));
    }
    private static String spell(String d) {
        StringBuilder b = new StringBuilder();
        for (char c : d.toCharArray()) b.append(b.length() > 0 ? " " : "").append(ONES[c - '0']);
        return b.toString();
    }
    static String cardinal(long n) {
        if (n < 20) return ONES[(int) n];
        if (n < 100) return TENS[(int) (n / 10)] + (n % 10 > 0 ? "-" + ONES[(int) (n % 10)] : "");
        if (n < 1000) return ONES[(int) (n / 100)] + " hundred" + (n % 100 > 0 ? " " + cardinal(n % 100) : "");
        StringBuilder b = new StringBuilder();
        for (int i = 3; i >= 0; i--) {
            long k = n / (long) Math.pow(1000, i) % (i == 3 ? Long.MAX_VALUE : 1000);
            if (k > 0) b.append(b.length() > 0 ? " " : "").append(cardinal(k)).append(BIG[i]);
        }
        return b.toString();
    }
    static String ordinal(int n) {
        String c = cardinal(n);
        int k = Math.max(c.lastIndexOf(' '), c.lastIndexOf('-')) + 1;
        String w = c.substring(k);
        String o = w.equals("one") ? "first" : w.equals("two") ? "second" : w.equals("three") ? "third" : w.equals("five") ? "fifth" : w.equals("eight") ? "eighth" : w.equals("nine") ? "ninth" : w.equals("twelve") ? "twelfth"
            : w.endsWith("y") ? w.substring(0, w.length() - 1) + "ieth" : w + "th";
        return c.substring(0, k) + o;
    }

    // ------------------------------------------------------------ Chinese

    private static final String ZH = "零一二三四五六七八九";
    /** Only what the voice does not read by itself: times, dates, telephone numbers, "3-5", and 兩 instead of 二. */
    static String chinese(String s) {
        s = each(s, "(?<![\\d-])0\\d{1,3}[- ]?\\d{3,4}[- ]?\\d{3,4}(?![\\d-])", m -> each(m.group().replaceAll("[- ]", ""), "\\d", d -> "" + ZH.charAt(d.group().charAt(0) - '0')));
        s = each(s, "(?<!\\d)(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*(?=[日號号])", m -> small(Integer.parseInt(m.group(1))) + "月" + small(Integer.parseInt(m.group(2))));
        s = each(s, "(?<=\\d)\\s?[-\u2013~\uff5e]\\s?(?=\\d)", m -> "到");
        s = each(s, "(?<![\\d:])([01]?\\d|2[0-4]):([0-5]\\d)(?::[0-5]\\d)?(?!\\d)", m -> {
            int h = Integer.parseInt(m.group(1)), min = Integer.parseInt(m.group(2));
            return hour(h) + "點" + (min == 0 ? "" : min == 30 ? "半" : min < 10 ? "零" + ZH.charAt(min) + "分" : small(min) + "分");
        });
        return each(s, "(?<![\\d.:/\\-])2(?=\\s*(?:個|点|點|分鐘|分钟|小時|小时|秒鐘|天|週|周(?!年)|星期|禮拜|礼拜|次|隻|只|杯|塊|块|本|張|张|位|歲|岁|份|件|句|首|集|關|关|局|場|场|包|碗|顆|颗|倍|千|萬|万|百))", m -> "兩");
    }
    private static String hour(int h) { return h == 2 ? "兩" : small(h); }
    private static String small(int n) { return n < 10 ? "" + ZH.charAt(n) : (n < 20 ? "" : "" + ZH.charAt(n / 10)) + "十" + (n % 10 > 0 ? "" + ZH.charAt(n % 10) : ""); }
}
