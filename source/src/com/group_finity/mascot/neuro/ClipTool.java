package com.group_finity.mascot.neuro;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Renders voice clips for library lines that don't have one yet, through NeoTTS on this PC.
 *   java -cp "Neurolings.jar;lib/*" com.group_finity.mascot.neuro.ClipTool [--all]
 * --all re-renders every Neuro/Evil line (full batch render on the PC).
 */
public final class ClipTool {
    static final Pattern SPEECH = Pattern.compile("[\\u4e00-\\u9fffA-Za-z]");

    private ClipTool() {}

    /** Same rules as tools_src/render_clips.py. */
    public static Map<String, List<String>> collect(File lines) throws Exception {
        Map<String, List<String>> s = new LinkedHashMap<String, List<String>>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(lines), StandardCharsets.UTF_8))) {
            LineLibrary.parse(r, s);
        }
        Map<String, List<String>> out = new LinkedHashMap<String, List<String>>();
        out.put("Neuron", new ArrayList<String>());
        out.put("Eviling", new ArrayList<String>());
        for (Map.Entry<String, List<String>> e : s.entrySet()) {
            String sec = e.getKey();
            for (String line : e.getValue()) {
                if (sec.equals("Squabble") || sec.equals("Makeup") || sec.startsWith("Chat")) {
                    for (String part : line.split("\\|")) {
                        part = part.trim();
                        if (part.startsWith("N:")) add(out, "Neuron", part.substring(2).trim());
                        else if (part.startsWith("E:")) add(out, "Eviling", part.substring(2).trim());
                    }
                    continue;
                }
                String ch = sec.split("\\.")[0];
                if (!out.containsKey(ch)) continue;
                if (sec.endsWith(".desktop") && line.contains("=>")) line = line.substring(line.indexOf("=>") + 2).trim();
                add(out, ch, line);
            }
        }
        return out;
    }

    static void add(Map<String, List<String>> out, String ch, String text) {
        text = Lang.recorded(ch, text);
        if (!SPEECH.matcher(text).find() || text.contains("{")) return;        // {x}, {t}: what the user has said goes in there, that is spoken live
        if (!out.get(ch).contains(text)) out.get(ch).add(text);
    }

    public static String fileName(String ch, String text) throws Exception {
        byte[] h = MessageDigest.getInstance("SHA-1").digest((ch + "\t" + text).getBytes(StandardCharsets.UTF_8));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 6; i++) b.append(String.format("%02x", h[i] & 0xff));
        return b.toString();
    }

    /** Every line in Chinese, and in English when there is a translation of it. Returns the number of new clips. */
    public static int renderMissing(boolean all, Consumer<String> log) throws Exception {
        final boolean own = LiveVoice.cpu();
        if (own) LiveVoice.warmUp(true);
        else if (!NeoTts.healthy() && !NeoTts.startIfConfigured()) {
            log.accept("找不到 NeoTTS（" + NeuroCfg.get("NeoTtsUrl") + "）。請先打開 NeoTTS 再試一次。");
            return 0;
        }
        int made = 0, failed = 0;
        for (Map.Entry<String, List<String>> e : collect(new File("./conf/neuro_lines.txt")).entrySet()) {
            String ch = e.getKey();
            for (String line : e.getValue()) for (String words : new String[]{line, Lang.in(ch, line, "en")}) {
                if (words == null || !SPEECH.matcher(words).find() || !all && VoiceClips.find(ch, words) != null) continue;
                byte[] wav = own ? LiveVoice.render(ch, words) : NeoTts.synth(ch, words);
                if (wav == null) { failed++; log.accept("失敗：" + ch + " " + words); continue; }
                VoiceClips.add(ch, words, wav);
                log.accept("完成 " + ++made + "：" + ch + " " + words);
            }
        }
        log.accept("新增 " + made + " 段語音" + (failed > 0 ? "，" + failed + " 段失敗" : "") + "。");
        return made;
    }

    public static void main(String[] args) throws Exception {
        Properties p = new Properties();
        File f = new File("./conf/settings.properties");
        if (f.exists()) try (FileInputStream in = new FileInputStream(f)) { p.load(in); }
        NeuroCfg.override = p;
        Lang.load();
        VoiceClips.load();
        boolean all = args.length > 0 && args[0].equals("--all");
        try {
            renderMissing(all, s -> System.out.println(s));
        } finally {
            NeoTts.stop();
            LiveVoice.stop();
        }
    }
}
