package com.group_finity.mascot.neuro;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.KeyStore;
import java.security.MessageDigest;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/**
 * Things from the internet, only when the user has asked for them (a part to be added, a song). Nothing about the user or this PC is sent along.
 * Whom to trust is asked of Windows, as every browser does: Java's own list does not know the certificates of virus scanners and companies.
 */
final class Net {
    private Net() {}
    static final String AGENT = "desktop-pet-client/1.0 (personal, non-commercial)";

    /** How far it is; returns false to stop it. */
    interface Progress { boolean at(long got, long all); }
    static final class Stopped extends IOException { Stopped() { super("stopped"); } }

    private static SSLSocketFactory factory;
    private static synchronized SSLSocketFactory windows() {
        if (factory == null) try {
            KeyStore k = KeyStore.getInstance("Windows-ROOT");
            k.load(null, null);
            TrustManagerFactory t = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            t.init(k);
            SSLContext c = SSLContext.getInstance("TLS");
            c.init(null, t.getTrustManagers(), null);
            factory = c.getSocketFactory();
        } catch (Exception e) { factory = HttpsURLConnection.getDefaultSSLSocketFactory(); }
        return factory;
    }

    static HttpURLConnection open(String url, boolean windows) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        if (windows && c instanceof HttpsURLConnection) ((HttpsURLConnection) c).setSSLSocketFactory(windows());
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", AGENT);
        return c;
    }

    /** The answer, after up to five "it is over there" (a redirect never leads away from https). */
    private static HttpURLConnection ask(String url, String json) throws IOException { return ask(url, json, 0); }
    /** {@code from}: only what comes after so many bytes, if they can do that. */
    private static HttpURLConnection ask(String url, String json, long from) throws IOException {
        IOException first = null;
        for (boolean windows : new boolean[]{true, false}) try {
            String u = url;
            for (int k = 0; k < 6; k++) {
                HttpURLConnection c = open(u, windows);
                c.setInstanceFollowRedirects(false);
                if (from > 0) c.setRequestProperty("Range", "bytes=" + from + "-");
                if (json != null) {
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json");
                    try (OutputStream o = c.getOutputStream()) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
                }
                int code = c.getResponseCode();
                if (code / 100 != 3) { if (code != 200 && !(code == 206 && from > 0)) { c.disconnect(); throw new Answer(code); } return c; }
                String to = c.getHeaderField("Location");
                c.disconnect();
                if (to == null) break;
                u = new URL(new URL(u), to).toString();
                if (url.startsWith("https:") && !u.startsWith("https:")) throw new IOException("not safe: " + u);
            }
            throw new IOException("too many redirects");
        } catch (javax.net.ssl.SSLException e) { if (first == null) first = e; else first.addSuppressed(e); }      // the other list of certificates may know it
        throw first;
    }

    static String text(String url) throws IOException { return text(url, null); }
    /** {@code json}: sent along (POST); null: just asked for. */
    static String text(String url, String json) throws IOException {
        HttpURLConnection c = ask(url, json);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] p = new byte[16384];
            for (int n; (n = in.read(p)) > 0; ) { b.write(p, 0, n); if (b.size() > 40000000) throw new IOException("too long"); }
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } finally { c.disconnect(); }
    }

    /** What the other side has answered instead of the file. */
    private static final class Answer extends IOException { final int code; Answer(int code) { super("answer " + code); this.code = code; } }
    /** It broke off; what has arrived is kept, and the next time it goes on from there. */
    static final class Broken extends IOException { Broken(Throwable why) { super("下載斷了，再按一次會接著下載", why); } }
    /** Between two tries, in ms (the tests are in a hurry). */
    static volatile long PAUSE_MS = 2000;

    /**
     * Into a file, which is there only when all of it has arrived and (with {@code sha256}) is what it should be.
     * {@code urls}: one address, or several with spaces between them that all have the same file: the next one is asked when one does not answer, has another file or breaks off for good.
     * With {@code sha256} it goes on where it broke off, also the next time. A large file with several addresses: all are tried for a moment and the quickest is taken; one that
     * becomes much slower than another is left for that one (a site that is quick in one country may take hours in another).
     */
    static void file(String urls, File to, String sha256, long most, Progress p) throws IOException {
        File part = new File(to.getPath() + ".part"), dir = to.getAbsoluteFile().getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no folder " + dir);
        if (sha256 == null) part.delete();
        Fetch f = new Fetch(part, most, p);
        boolean keep = false;
        IOException last = null;
        try {
            f.begin();
            final String[] u = urls.trim().split("\\s+");
            final double[] speed = sha256 != null && u.length > 1 && most >= LARGE ? f.race(u) : null;       // bytes in a second
            java.util.List<Integer> left = new java.util.ArrayList<Integer>(); for (int i = 0; i < u.length; i++) left.add(i);
            for (int changes = 0; !left.isEmpty(); ) {
                if (speed != null) left.sort((x, y) -> Double.compare(speed[y], speed[x]));                      // as they stand where nothing is known
                final int now = left.get(0); String url = u[now]; boolean stays = false;
                f.other = speed != null && left.size() > 1 && changes < 6 ? speed[left.get(1)] : 0;
                if (speed != null) log.info("download from " + new URL(url).getHost() + " (" + Math.round(speed[now] / 1000) + " KB/s, " + (f.got >> 20) + " MB are there)");
                for (int idle = 0; ; ) {
                    long before = f.got;
                    try {
                        f.from(url);
                        if (sha256 == null || sha256.equalsIgnoreCase(f.sum())) {
                            f.close();
                            Files.move(part.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
                            return;
                        }
                        last = new IOException("not the right file: " + url);
                        boolean again = before > 0;                              // perhaps what was there already was not right: once more, all of it
                        f.empty();
                        if (!again) break;
                    } catch (Stopped e) { throw e; }
                    catch (Slow e) { speed[now] = e.speed; changes++; stays = true; break; }
                    catch (Answer e) { if (last == null || !(last.getCause() instanceof Answer)) last = new IOException(url + ": " + e.getMessage(), e); if (e.code == 416 && before > 0) f.empty(); else break; }
                    catch (IOException e) {
                        last = new IOException(url + ": " + e, e);
                        if (sha256 == null) throw e;
                        if (f.other > 0 && e instanceof java.net.SocketTimeoutException) { speed[now] = 0; changes++; stays = true; break; }      // nothing comes any more
                        idle = f.got > before ? 0 : idle + 1;
                        if (idle > 1) break;
                        f.rest(PAUSE_MS);
                    }
                }
                if (!stays) left.remove(0);
            }
            keep = sha256 != null && f.got > 0;
            throw keep ? new Broken(last) : last;
        } finally { f.close(); if (!keep) part.delete(); }
    }

    /** From this size on it is worth asking who is quick. How long that takes at most, and how often is looked whether it still is, in ms (the tests are in a hurry). */
    static volatile long LARGE = 8000000, RACE_MS = 5000, LOOK_MS = 15000;
    private static final java.util.logging.Logger log = java.util.logging.Logger.getLogger(Net.class.getName());
    /** Another address was at least three times as quick. */
    private static final class Slow extends IOException { final double speed; Slow(double speed) { super("slow"); this.speed = speed; } }

    /** One file on its way here, from wherever it comes. */
    private static final class Fetch {
        final File part; final long most; final Progress p;
        long got = 0, all = -1;
        private MessageDigest d; private java.io.RandomAccessFile out;
        double other = 0;                                             // how quick the next best address was; 0: there is none
        /** All at the same time for a moment, what comes is thrown away: bytes in a second, 0 for one that does not answer in time. */
        double[] race(String[] urls) throws IOException {
            final int n = urls.length; final long[] bytes = new long[n], first = new long[n], last = new long[n]; final boolean[] done = new boolean[n]; final boolean[] over = {false}; final long at = got;
            for (int i = 0; i < n; i++) { final int k = i; Thread t = new Thread(() -> {
                HttpURLConnection c = null;
                try {
                    c = ask(urls[k], null, at); String type = c.getContentType(); if (type != null && type.startsWith("text/html")) return;
                    try (InputStream in = c.getInputStream()) { byte[] b = new byte[32768]; for (int m; (m = in.read(b)) > 0; ) { synchronized (over) { long now = System.nanoTime(); if (first[k] == 0) first[k] = now; bytes[k] += m; last[k] = now; if (over[0] || now - first[k] > 3000000000L || bytes[k] > 12000000) break; } } }
                } catch (Throwable e) { log.fine("race: " + urls[k] + " " + e); }
                finally { if (c != null) c.disconnect(); synchronized (over) { done[k] = true; } }
            }, "Neuro-Race"); t.setDaemon(true); t.start(); }
            for (long end = System.currentTimeMillis() + RACE_MS; System.currentTimeMillis() < end; ) { boolean all = true; synchronized (over) { for (boolean x : done) all &= x; } if (all) break; rest(50); }
            double[] v = new double[n]; long now = System.nanoTime();
            synchronized (over) { over[0] = true; for (int i = 0; i < n; i++) v[i] = bytes[i] == 0 ? 0 : bytes[i] * 1e9 / Math.max(50000000L, (done[i] ? last[i] : now) - first[i]); }
            return v;
        }
        Fetch(File part, long most, Progress p) { this.part = part; this.most = most; this.p = p; }
        void tell() throws Stopped { if (p != null && !p.at(got, all)) throw new Stopped(); }
        /** What is there from the last time. */
        void begin() throws IOException {
            try { d = MessageDigest.getInstance("SHA-256"); } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
            out = new java.io.RandomAccessFile(part, "rw");
            if (out.length() > most) out.setLength(0);
            byte[] b = new byte[1 << 18];
            for (int n; (n = out.read(b)) > 0; ) { d.update(b, 0, n); got += n; }
        }
        void empty() throws IOException { out.setLength(0); out.seek(0); d.reset(); got = 0; all = -1; }
        String sum() throws IOException {
            StringBuilder h = new StringBuilder();
            try { for (byte x : ((MessageDigest) d.clone()).digest()) h.append(String.format("%02x", x & 255)); } catch (CloneNotSupportedException e) { throw new IOException(e); }
            return h.toString();
        }
        void from(String url) throws IOException {
            HttpURLConnection c = ask(url, null, got);
            try (InputStream in = c.getInputStream()) {
                String range = c.getHeaderField("Content-Range");
                String type = c.getContentType();
                if (got > 0 && type != null && type.startsWith("text/html")) throw new Answer(200);                                              // a page instead of the file: what is there already is worth more
                if (got > 0 && (c.getResponseCode() != 206 || range == null || !range.startsWith("bytes " + got + "-"))) empty();       // it cannot go on in the middle
                if (got == 0 && c.getResponseCode() == 206) throw new IOException("a part that was not asked for");
                long size = c.getContentLengthLong(), end = size < 0 ? -1 : got + size;
                if (end > most) throw new IOException("too large: " + end);
                all = end;
                byte[] b = new byte[65536];
                long since = System.nanoTime(), had = got;
                for (int n; (n = in.read(b)) > 0; ) {
                    if (other > 0 && System.nanoTime() - since > LOOK_MS * 1000000L) {
                        double v = (got - had) * 1e9 / (System.nanoTime() - since); if (v * 3 < other) throw new Slow(v);
                        since = System.nanoTime(); had = got;
                    }
                    if (got + n > most) throw new IOException("too large");
                    out.write(b, 0, n); d.update(b, 0, n); got += n;
                    tell();
                }
                if (end > 0 && got != end) throw new IOException("only " + got + " of " + end);
            } finally { c.disconnect(); }
        }
        void rest(long ms) throws IOException {
            for (long end = System.currentTimeMillis() + ms; System.currentTimeMillis() < end; ) {
                tell();
                try { Thread.sleep(100); } catch (InterruptedException e) { throw new Stopped(); }
            }
        }
        void close() { try { if (out != null) out.close(); } catch (IOException e) { } }
    }
}
