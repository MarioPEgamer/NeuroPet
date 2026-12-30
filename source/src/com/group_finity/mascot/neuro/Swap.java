package com.group_finity.mascot.neuro;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Puts the files of a new version in the place of the old ones while the pet is closed, and starts it again. Runs by itself, from a copy of the program (update/swap.jar), in the folder of the pet,
 * and uses nothing else of it. The old files go to update/old first; when anything goes wrong all of them are put back. Also when the new version does not come up: it takes update/done.txt away as soon as
 * it runs (Updater.after); when that does not happen and nothing holds the program any more, the old version is put back and started. A new Java may come along in a folder of its own (java25/), with a Start.bat that uses it.
 *   update/files   the new ones        update/old   the old ones        update/done.txt   how it went, for the pet to tell
 */
public final class Swap {
    private Swap() {}
    static final String JAR = "Neurolings.jar";
    private static PrintWriter out;
    private static void say(String s) { if (out != null) { out.println(s); out.flush(); } }

    public static void main(String[] a) throws Exception {
        Path here = new File(".").getAbsoluteFile().toPath().normalize();
        out = new PrintWriter(new java.io.OutputStreamWriter(new java.io.FileOutputStream("update/swap.log"), StandardCharsets.UTF_8));
        javax.swing.JWindow w = a.length > 1 ? sign(words(here)) : null;
        String how;
        try { closed(here); run(here); how = "ok"; } catch (Throwable t) { how = "" + t; if (out != null) t.printStackTrace(out); }
        say(how);
        Files.write(here.resolve("update/done.txt"), ((how.equals("ok") ? "ok" : "failed") + "\t" + a[0] + "\t" + how.replaceAll("[\\t\\r\\n]+", " ")).getBytes(StandardCharsets.UTF_8));
        start();
        if (w != null) { Thread.sleep(1500); w.dispose(); }
        if (how.equals("ok") && !up(here)) {
            say("the new version does not start");
            try { back(here); how = "it did not start"; } catch (Throwable t) { how = "not put back " + t; if (out != null) t.printStackTrace(out); }
            say(how);
            Files.write(here.resolve(DONE), ("failed\t" + a[0] + "\t" + how.replaceAll("[\\t\\r\\n]+", " ")).getBytes(StandardCharsets.UTF_8));
            start();
        }
        out.close();
        System.exit(0);
    }

    private static final String DONE = "update/done.txt", KEEP = "update/keep";
    /** True: the new version is there, or something holds the program and nobody can say (then nothing is touched). False: it is not, and nothing runs. */
    static boolean up(Path here) throws Exception {
        long patience = Long.getLong("neuro.swapPatience", 75000), end = System.currentTimeMillis() + patience, last = end + 1200000; int free = 0;
        while (System.currentTimeMillis() < last) {
            if (!Files.exists(here.resolve(DONE))) { say("it is up"); return true; }
            if (System.currentTimeMillis() > end) { free = idle(here) ? free + 1 : 0; if (free >= 3) return !Files.exists(here.resolve(DONE)); }      // (Java that could not start it may show its message: until that is closed it holds the program)
            Thread.sleep(1000);
        }
        say("nobody can say"); return true;
    }
    /** Nobody has the program open: it can be renamed. */
    private static boolean idle(Path here) {
        Path jar = here.resolve(JAR), aside = here.resolve(JAR + ".aside");
        try { Files.move(jar, aside, StandardCopyOption.ATOMIC_MOVE); } catch (IOException e) { return false; }
        for (int i = 0; ; i++) try { Files.move(aside, jar, StandardCopyOption.ATOMIC_MOVE); return true; } catch (IOException e) { if (i > 40) return false; try { Thread.sleep(100); } catch (InterruptedException x) { } }
    }
    /** What was replaced, in this order, and which of it was not there before. */
    private static final List<Path> done = new ArrayList<Path>(); private static final Set<Path> fresh = new HashSet<Path>();
    /** The old version again, and the settings as they were before the new one saw them. */
    static void back(Path here) throws IOException {
        undo(here);
        Path keep = here.resolve(KEEP); if (Files.isDirectory(keep)) try (java.nio.file.DirectoryStream<Path> d = Files.newDirectoryStream(keep)) { for (Path f : d) put(f, here.resolve("conf").resolve(f.getFileName().toString())); }
    }
    private static void undo(Path here) {
        Path old = here.resolve("update/old"); say("putting back " + done.size());
        for (int i = done.size() - 1; i >= 0; i--) { Path r = done.get(i); try { if (fresh.contains(r)) Files.deleteIfExists(here.resolve(r)); else if (Files.exists(old.resolve(r))) put(old.resolve(r), here.resolve(r)); } catch (Throwable x) { say("not put back: " + r + " " + x); } }
    }
    private static boolean same(Path a, Path b) throws IOException {
        if (Files.size(a) != Files.size(b)) return false;
        try (java.io.InputStream x = new java.io.BufferedInputStream(Files.newInputStream(a), 1 << 16); java.io.InputStream y = new java.io.BufferedInputStream(Files.newInputStream(b), 1 << 16)) { for (int c; (c = x.read()) == y.read(); ) if (c < 0) return true; return false; }
    }

    static final String WORDS = "sign.txt";
    /** What the sign says, in the language of the user. */
    static String words(Path here) { try { return new String(Files.readAllBytes(here.resolve("update").resolve(WORDS)), StandardCharsets.UTF_8).trim(); } catch (IOException e) { return "NeuroPet"; } }

    /** A small sign meanwhile. */
    private static javax.swing.JWindow sign(String text) {
        try {
            javax.swing.JWindow w = new javax.swing.JWindow(); javax.swing.JLabel l = new javax.swing.JLabel(text);
            l.setFont(new java.awt.Font("Microsoft JhengHei UI", java.awt.Font.BOLD, 15)); l.setForeground(java.awt.Color.WHITE); l.setOpaque(true); l.setBackground(new java.awt.Color(0x2B, 0x22, 0x3D)); l.setBorder(new javax.swing.border.EmptyBorder(16, 22, 16, 22));
            w.setContentPane(l); w.setAlwaysOnTop(true); w.setFocusableWindowState(false); w.pack();
            java.awt.Rectangle s = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds(); w.setLocation(s.x + s.width - w.getWidth() - 20, s.y + s.height - w.getHeight() - 20); w.setVisible(true);
            return w;
        } catch (Throwable t) { return null; }
    }

    /** Waits until the pet is gone: it holds update/open.lock, and nobody can rename a program that is running. */
    static void closed(Path here) throws Exception {
        long end = System.currentTimeMillis() + Long.getLong("neuro.swapWait", 60000);
        try (RandomAccessFile f = new RandomAccessFile(here.resolve("update/open.lock").toFile(), "rw")) {
            java.nio.channels.FileLock l;
            while ((l = f.getChannel().tryLock()) == null) { if (System.currentTimeMillis() > end) throw new IOException("the pet is still open"); Thread.sleep(200); }
            l.release();
        }
        Path jar = here.resolve(JAR), aside = here.resolve(JAR + ".aside");
        while (true) try { Files.move(jar, aside, StandardCopyOption.ATOMIC_MOVE); Files.move(aside, jar, StandardCopyOption.ATOMIC_MOVE); return; }
        catch (IOException e) { if (!Files.exists(jar) && Files.exists(aside)) Files.move(aside, jar); if (System.currentTimeMillis() > end) throw new IOException("the pet is still open", e); Thread.sleep(300); }
    }

    static void run(Path here) throws IOException {
        Path from = here.resolve("update/files"), old = here.resolve("update/old");
        List<Path> all = new ArrayList<Path>();
        try (java.util.stream.Stream<Path> s = Files.walk(from)) { s.filter(Files::isRegularFile).forEach(p -> { if (!from.relativize(p).toString().equals(JAR)) all.add(from.relativize(p)); }); }
        if (Files.exists(from.resolve(JAR))) all.add(java.nio.file.Paths.get(JAR));             // the program comes last: until then the old version is whole enough to start
        if (all.isEmpty()) throw new IOException("nothing to put there");
        clear(old.toFile());
        done.clear(); fresh.clear(); clear(here.resolve(KEEP).toFile()); Files.createDirectories(here.resolve(KEEP));
        for (String f : new String[]{"settings.properties", "songlists.tsv", "songcounts.tsv", "diary.tsv", "cookies.tsv", "memory.txt", "reminders.tsv"}) if (Files.exists(here.resolve("conf").resolve(f))) Files.copy(here.resolve("conf").resolve(f), here.resolve(KEEP).resolve(f));
        try {
            for (Path r : all) {
                Path to = here.resolve(r), was = old.resolve(r);
                String song = r.toString().replace('\\', '/');
                if (song.matches("songs/[^/]+\\.(?:mp3|wma|wav|m4a|lrc)") && Files.exists(to)) { say("kept " + song); continue; }      // the songs are the user's
                if (Files.exists(to) && same(from.resolve(r), to)) continue;                       // (also: this very Java, which cannot be replaced while it runs)
                if (Files.exists(to)) { Files.createDirectories(was.getParent()); again(() -> Files.copy(to, was, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)); } else fresh.add(r);
                String n = r.toString().replace('\\', '/');
                if (n.startsWith("voice/") && n.endsWith("/manifest.tsv") && Files.exists(to)) own(from.resolve(r), to);
                put(from.resolve(r), to);
                done.add(r);
            }
            say(all.size() + " files, " + fresh.size() + " of them new");
        } catch (Throwable t) {
            undo(here);
            throw t instanceof IOException ? (IOException) t : new IOException(t);
        }
    }

    interface Does { void it() throws IOException; }
    /** A virus scanner may be looking at it just now. */
    private static void again(Does d) throws IOException {
        for (int i = 0; ; i++) try { d.it(); return; } catch (IOException e) { if (i >= 8) throw e; try { Thread.sleep(250); } catch (InterruptedException x) { throw e; } }
    }
    private static void put(Path from, Path to) throws IOException {
        Files.createDirectories(to.getParent()); Path t = to.resolveSibling(to.getFileName() + ".new");
        try { again(() -> Files.copy(from, t, StandardCopyOption.REPLACE_EXISTING)); again(() -> Files.move(t, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)); } finally { Files.deleteIfExists(t); }
    }

    /** The list of recordings: what the pet has recorded by itself on this PC stays in it. */
    private static void own(Path fresh, Path now) throws IOException {
        List<String> f = Files.readAllLines(fresh, StandardCharsets.UTF_8), all = new ArrayList<String>(); Set<String> have = new HashSet<String>();
        for (String l : f) if (!l.isEmpty()) { all.add(l); have.add(key(l)); }
        int n = all.size();
        for (String l : Files.readAllLines(now, StandardCharsets.UTF_8)) if (!l.isEmpty() && have.add(key(l))) all.add(l);
        if (all.size() > n) Files.write(fresh, (String.join("\n", all) + "\n").getBytes(StandardCharsets.UTF_8));
    }
    private static String key(String l) { String[] c = l.split("\t", 3); return c.length > 1 ? c[0] + "\t" + c[1] : l; }

    /** Only for folders in update/. */
    static void clear(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) { if (f.isDirectory()) clear(f); else f.delete(); } d.delete(); }

    private static void start() throws IOException {
        File bat = new File("Start.bat");
        ProcessBuilder p = bat.isFile() ? new ProcessBuilder(System.getenv("SystemRoot") + "\\System32\\cmd.exe", "/c", ".\\Start.bat") : new ProcessBuilder(System.getProperty("java.home") + "\\bin\\javaw.exe", "-Xmx512m", "-Dfile.encoding=UTF-8", "-jar", JAR);
        p.directory(new File(".").getAbsoluteFile()); p.redirectErrorStream(true); p.redirectOutput(new File("update/start.log")); p.start();
    }
}
