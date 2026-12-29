package com.group_finity.mascot.neuro;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;

/** Plays short WAV clips per speaker; everything fails silently. */
public final class AudioOut {
    private static final Logger log = Logger.getLogger(AudioOut.class.getName());
    private static final Map<Object, Clip> playing = new HashMap<Object, Clip>();
    private static final Random rnd = new Random();
    /** For tests: last thing played ("clip:..." / "wav:bytes" / "squeak"). */
    public static volatile String lastPlayed = null;
    public static volatile boolean disabledForTest = false;
    /** Test hook: who plays what, as in lastPlayed. */
    public static volatile java.util.function.BiConsumer<Object, String> heard = null;

    private AudioOut() {}

    public static boolean playFile(Object owner, File f) {
        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            if (Hush.silent()) { stop(owner); return true; }
            lastPlayed = "clip:" + f.getName();
            if (heard != null) heard.accept(owner, lastPlayed);
            return play(owner, f.getName().endsWith(".m4a") ? Score.clip(f) : AudioSystem.getAudioInputStream(in));
        } catch (Throwable t) {
            log.log(Level.FINE, "clip play failed " + f, t);
            return false;
        }
    }

    public static boolean playWavBytes(Object owner, byte[] wav) {
        try {
            if (Hush.silent()) { stop(owner); return true; }
            lastPlayed = "wav:" + wav.length;
            if (heard != null) heard.accept(owner, lastPlayed);
            return play(owner, AudioSystem.getAudioInputStream(new BufferedInputStream(new ByteArrayInputStream(wav))));
        } catch (Throwable t) {
            log.log(Level.FINE, "wav play failed", t);
            return false;
        }
    }

    private static boolean play(Object owner, AudioInputStream ais) throws Exception {
        stop(owner);
        if (Hush.silent()) return true;
        if (disabledForTest) return true;
        final Clip clip = AudioSystem.getClip();
        clip.open(ais);
        try {
            FloatControl g = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            double vol = Math.max(0, Math.min(100, NeuroCfg.i("VoiceVolume"))) / 100.0;
            float db = vol <= 0.001 ? g.getMinimum() : (float) (20 * Math.log10(vol));
            g.setValue(Math.max(g.getMinimum(), Math.min(g.getMaximum(), db)));
        } catch (Throwable t) { }
        clip.addLineListener(e -> { if (e.getType() == LineEvent.Type.STOP) { try { clip.close(); } catch (Throwable x) { } } });
        synchronized (playing) { playing.put(owner, clip); }
        clip.start();
        return true;
    }

    public static boolean isPlaying(Object owner) {
        synchronized (playing) { Clip c = playing.get(owner); return c != null && c.isOpen() && c.isRunning(); }
    }

    public static void stop(Object owner) {
        Clip c;
        synchronized (playing) { c = playing.remove(owner); }
        if (c != null) { try { c.stop(); c.close(); } catch (Throwable t) { } }
    }

    public static void stopAll() {
        Object[] keys;
        synchronized (playing) { keys = playing.keySet().toArray(); }
        for (Object k : keys) stop(k);
    }

    /** Where the user can put sounds for Tutel (wav, mp3, m4a): one of them each time it says something, instead of the chirps. */
    static File turtleFolder = new File("voice/Tuteling");
    private static File lastTurtle;
    /** What Tutel sounds like: one of the user's own files, never the same twice in a row; a file that cannot be played is left out; the chirps when there is none. */
    public static void turtle(final Object owner) {
        if (Hush.silent()) return;
        String[] any = turtleFolder.list();
        if (any == null || any.length == 0) { turtleNow(owner); return; }
        Thread t = new Thread("Neuro-Turtle") { @Override public void run() { turtleNow(owner); } };       // the first mp3 takes Windows two seconds
        t.setDaemon(true); t.start();
    }
    static synchronized void turtleNow(Object owner) {
        File[] all = turtleFolder.listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(wav|mp3|m4a)"));
        java.util.List<File> l = new java.util.ArrayList<File>(all == null ? java.util.Collections.<File>emptyList() : java.util.Arrays.asList(all));
        java.util.Collections.shuffle(l, rnd);
        if (l.remove(lastTurtle)) l.add(lastTurtle);
        for (File f : l) if (own(owner, f)) { lastTurtle = f; return; }
        playWavBytes(owner, squeakWav(1 + rnd.nextInt(3)));
    }
    private static boolean own(Object owner, File f) {
        if (f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".wav") && playFile(owner, f)) return true;
        try { if (!play(owner, Score.clip(f))) return false; }                                  // Windows reads it: mp3, m4a, and the kinds of wav Java does not know
        catch (Throwable t) { log.log(Level.WARNING, "cannot play " + f.getName() + " for Tutel: " + t); return false; }
        lastPlayed = "clip:" + f.getName(); if (heard != null) heard.accept(owner, lastPlayed);
        return true;
    }

    /** Tutel noises: 1-4 synthesized chirps, generated in code (no files). */
    public static byte[] squeakWav(int chirps) {
        int sr = 22050;
        java.io.ByteArrayOutputStream pcm = new java.io.ByteArrayOutputStream();
        for (int c = 0; c < chirps; c++) {
            double f0 = 900 + rnd.nextInt(700), f1 = f0 * (1.3 + rnd.nextDouble() * 0.6);
            if (rnd.nextBoolean()) { double t = f0; f0 = f1; f1 = t; }
            int n = (int) (sr * (0.06 + rnd.nextDouble() * 0.06));
            double ph = 0;
            for (int i = 0; i < n; i++) {
                double x = (double) i / n, f = f0 + (f1 - f0) * x;
                ph += 2 * Math.PI * f / sr;
                double env = Math.sin(Math.PI * x);
                double s = (Math.sin(ph) + 0.25 * Math.sin(2 * ph)) * env * 0.35;
                short v = (short) (s * 32767);
                pcm.write(v & 0xff); pcm.write((v >> 8) & 0xff);
            }
            int gap = (int) (sr * (0.03 + rnd.nextDouble() * 0.05));
            for (int i = 0; i < gap * 2; i++) pcm.write(0);
        }
        return wav(pcm.toByteArray(), sr);
    }

    /** Two notes of a little bell, before a reminder. */
    public static byte[] chimeWav() {
        int sr = 22050, n = (int) (sr * 1.15);
        byte[] pcm = new byte[n * 2];
        double[][] notes = {{0, 1318.5}, {0.17, 1760}};
        for (int i = 0; i < n; i++) {
            double t = (double) i / sr, s = 0;
            for (double[] k : notes) if (t >= k[0]) {
                double x = t - k[0], env = Math.min(1, x / 0.004) * Math.exp(-x * 5.5);
                s += env * (Math.sin(2 * Math.PI * k[1] * x) + 0.35 * Math.exp(-x * 6) * Math.sin(2 * Math.PI * k[1] * 2.01 * x) + 0.12 * Math.exp(-x * 12) * Math.sin(2 * Math.PI * k[1] * 3.98 * x)) * 0.2;
            }
            short v = (short) (Math.max(-1, Math.min(1, s * Math.min(1, (n - i) / (sr * 0.05)))) * 32767);
            pcm[2 * i] = (byte) v; pcm[2 * i + 1] = (byte) (v >> 8);
        }
        return wav(pcm, sr);
    }

    public static byte[] wav(byte[] pcm16mono, int sr) {
        try {
            AudioFormat fmt = new AudioFormat(sr, 16, 1, true, false);
            AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm16mono), fmt, pcm16mono.length / 2);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            AudioSystem.write(ais, javax.sound.sampled.AudioFileFormat.Type.WAVE, out);
            return out.toByteArray();
        } catch (Exception e) { return new byte[0]; }
    }
}
