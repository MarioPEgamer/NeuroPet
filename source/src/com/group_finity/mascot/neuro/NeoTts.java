package com.group_finity.mascot.neuro;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * NeoTTS (https://github.com/CommentOut64/neo-tts) client, matching its FastAPI backend:
 *   GET  /health                  -> {"status":"ok"}
 *   GET  /v1/voices               -> [VoiceProfile{name,...}]
 *   POST /v1/audio/speech  JSON   {input, voice, model:"gpt-sovits-v2", response_format:"wav", text_lang, ...} -> audio/wav
 *        409 when another inference task is running.
 *   POST /v1/system/prepare-exit  -> asks the backend to release resources before exit.
 * Only used for live (LLM) lines; library lines use pre-rendered clips.
 */
public final class NeoTts {
    private static final Logger log = Logger.getLogger(NeoTts.class.getName());
    private static volatile Process started = null;
    private static volatile long lastUse = 0;
    private static volatile long healthAt = 0;
    private static volatile boolean healthy = false;
    /** Test hook: request body of the last synth call. */
    public static volatile String lastRequest = null;

    private NeoTts() {}

    static String base() { String u = NeuroCfg.get("NeoTtsUrl"); return u.endsWith("/") ? u.substring(0, u.length() - 1) : u; }

    public static boolean healthy() {
        long now = System.currentTimeMillis();
        if (now - healthAt < 15000) return healthy;
        healthAt = now;
        try {
            Http.Resp r = Http.request("GET", base() + "/health", null, 600, 1500);
            healthy = r.code == 200 && r.text().contains("ok");
        } catch (Throwable t) { healthy = false; }
        return healthy;
    }

    /** The names of its voices, or null when it does not say. */
    private static List<String> ask() {
        try {
            Http.Resp r = Http.request("GET", base() + "/v1/voices", null, 800, 3000);
            if (r.code != 200 || !r.text().trim().startsWith("[")) return null;
            List<String> out = new ArrayList<String>();
            String t = r.text();
            int i = 0;
            while ((i = t.indexOf("\"name\"", i)) >= 0) { String v = Http.str(t.substring(i), "name"); if (v != null) out.add(v); i += 6; }
            return out;
        } catch (Throwable t) { return null; }
    }

    public static List<String> voices() { List<String> l = ask(); return l == null ? new ArrayList<String>() : l; }

    private static volatile List<String> names = null;
    private static volatile long namesAt = 0;
    private static volatile String namesFrom = "";
    /** As voices(), but asked again only after a while; null when it does not say. */
    private static List<String> known() {
        String from = base();
        if (System.currentTimeMillis() - namesAt > 10000 || !from.equals(namesFrom)) { names = ask(); namesFrom = from; namesAt = System.currentTimeMillis(); }
        return names;
    }

    /** The voice as NeoTTS writes it ("Neuro" for "neuro" too), or null when it is not there. */
    static String match(String want, List<String> there) {
        for (String v : there) if (v.equals(want)) return v;
        for (String v : there) if (v.trim().equalsIgnoreCase(want.trim())) return v;
        return null;
    }

    /** It is open, but has no voice with the name in the settings: these names. "" when nothing is wrong, or it does not say. set: only hers, null: both. */
    static String lacks(String set) {
        List<String> there = known();
        if (there == null) return "";
        List<String> no = new ArrayList<String>();
        for (String s : new String[]{"Neuron", "Eviling"}) {
            String v = voiceFor(s);
            if (v == null || set != null && !s.equals("Weuron".equals(set) ? "Neuron" : set) || match(v, there) != null || no.contains(v)) continue;
            no.add(v);
        }
        return String.join(", ", no);
    }

    public static String voiceFor(String set) {
        if ("Weuron".equals(set)) set = "Neuron";
        String v = NeuroCfg.get("NeoTtsVoice" + set);
        return v.isEmpty() ? null : v;
    }

    public static String buildRequest(String text, String voice) {
        return "{\"input\":" + Http.q(text) + ",\"voice\":" + Http.q(voice) + ",\"model\":\"gpt-sovits-v2\",\"response_format\":\"wav\""
            + ",\"text_lang\":" + Http.q(Lang.written(text, "en") ? "en" : NeuroCfg.get("NeoTtsTextLang")) + ",\"text_split_method\":\"cut5\"}";
    }

    /** Synthesizes a line; returns WAV bytes or null. Starts NeoTTS first if a start command is configured. */
    public static byte[] synth(String set, String text) {
        String voice = voiceFor(set);
        if (voice == null || text == null || text.trim().isEmpty()) return null;
        try {
            if (!healthy() && !startIfConfigured()) return null;
            lastUse = System.currentTimeMillis();
            List<String> there = known();
            if (there != null) {
                String same = match(voice, there);
                if (same == null) { log.warning("NeoTTS has no voice \"" + voice + "\", only " + there); return null; }
                voice = same;
            }
            String body = buildRequest(Aloud.words(text), voice);
            lastRequest = body;
            Http.Resp r = Http.request("POST", base() + "/v1/audio/speech", body, 1500, 90000);
            lastUse = System.currentTimeMillis();
            if (r.code != 200 || r.body.length < 100) { log.fine("neotts http " + r.code + " " + r.text()); return null; }
            return r.body;
        } catch (Throwable t) {
            log.log(Level.FINE, "neotts failed", t);
            healthAt = 0;
            return null;
        }
    }

    /** Starts the backend with the configured command (only if set) and waits up to 90 s for /health. */
    static synchronized boolean startIfConfigured() {
        String cmd = NeuroCfg.get("NeoTtsStartCommand");
        if (cmd.isEmpty()) return false;
        if (started != null && started.isAlive()) return waitHealthy(90000);
        try {
            List<String> parts = splitCommand(cmd);
            ProcessBuilder pb = new ProcessBuilder(parts);
            String wd = NeuroCfg.get("NeoTtsWorkDir");
            if (!wd.isEmpty()) pb.directory(new File(wd));
            else if (new File(parts.get(0)).getParentFile() != null) pb.directory(new File(parts.get(0)).getParentFile());
            pb.redirectErrorStream(true);
            pb.redirectOutput(new File("./NeoTTS_backend.log"));
            started = pb.start();
            log.info("Started NeoTTS: " + cmd);
            return waitHealthy(90000);
        } catch (Throwable t) {
            log.log(Level.WARNING, "could not start NeoTTS", t);
            return false;
        }
    }

    private static boolean waitHealthy(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            healthAt = 0;
            if (healthy()) return true;
            if (started != null && !started.isAlive()) return false;
            try { Thread.sleep(1500); } catch (InterruptedException e) { return false; }
        }
        return false;
    }

    static List<String> splitCommand(String cmd) {
        List<String> out = new ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        boolean q = false;
        for (char c : cmd.toCharArray()) {
            if (c == '"') { q = !q; continue; }
            if (c == ' ' && !q) { if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); } continue; }
            cur.append(c);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    /** Called periodically: stops a NeoTTS we started ourselves after the idle time. Never stops one the user started. */
    public static void idleCheck(boolean forceBusy) {
        Process p = started;
        if (p == null || !p.isAlive()) return;
        long idle = System.currentTimeMillis() - lastUse;
        if (forceBusy || idle > NeuroCfg.i("NeoTtsIdleMinutes") * 60000L) stop();
    }

    public static synchronized void stop() {
        Process p = started;
        if (p == null) return;
        try { Http.request("POST", base() + "/v1/system/prepare-exit", "{}", 800, 5000); } catch (Throwable t) { }
        try { p.destroy(); } catch (Throwable t) { }
        started = null;
        healthAt = 0;
        log.info("Stopped NeoTTS (idle or busy)");
    }

    public static boolean weStartedIt() { return started != null && started.isAlive(); }
}
