package com.group_finity.mascot.neuro;

import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinBase;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Performance / busy detection. Sampled on the brain thread every few seconds; cheap. */
public final class Perf {
    private static volatile boolean busy = false;
    private static volatile String reason = "";
    private static volatile double cpuAvg = -1;
    private static long lastGpu = 0, lastProc = 0, lastPort = 0;
    private static volatile int gpuUtil = -1;
    private static volatile boolean procHit = false, portHit = false;
    private static volatile String procName = "";
    private static String nvsmi = null;
    private static boolean nvsmiChecked = false;
    /** Test hooks (percent, or -1 = real). */
    public static volatile int mockCpu = -1, mockGpu = -1;

    /** Work of the pets themselves that is going on: the small model thinks, the voice gets ready or is made. */
    private static final AtomicInteger own = new AtomicInteger();
    private static volatile long ownEnd = 0;
    private static long sampledAt = 0;

    private Perf() {}

    /** Around such work. The processor is loaded then, but that is no reason to go quiet. */
    static void own(boolean begins) {
        if (begins) own.incrementAndGet();
        else { ownEnd = System.currentTimeMillis(); own.decrementAndGet(); }
    }

    public static boolean isBusy() { return busy; }
    public static String reason() { return reason; }
    public static int gpu() { return gpuUtil; }
    /** Only the processor: what matters for drawing the mascots. A busy graphics card (rendering, ComfyUI) does not slow that down. */
    static boolean cpuBusy() { return NeuroCfg.on("PerfDetect") && cpuAvg >= NeuroCfg.i("CpuBusyPercent"); }

    /** Busy = game mode, high CPU/GPU, a listed process or port, or a full-screen app. */
    public static void sample() {
        if (!NeuroCfg.on("PerfDetect")) { busy = false; reason = ""; return; }
        long now = System.currentTimeMillis();
        String why = null;
        double cpu = cpu();                                            // the average since the last sample
        boolean ours = own.get() > 0 || ownEnd >= sampledAt;
        sampledAt = now;
        if (cpu >= 0 && !ours) cpuAvg = cpuAvg < 0 ? cpu : cpuAvg * 0.6 + cpu * 0.4;
        if (NeuroCfg.on("PerfCpu") && cpuAvg >= NeuroCfg.i("CpuBusyPercent")) why = "CPU " + Math.round(cpuAvg) + "%";
        if (mockGpu >= 0) gpuUtil = mockGpu;
        else if (NeuroCfg.on("PerfGpu") && now - lastGpu > 10000 && !ours) { lastGpu = now; gpuUtil = nvidiaSmi(); }
        if (why == null && NeuroCfg.on("PerfGpu") && gpuUtil >= NeuroCfg.i("GpuBusyPercent")) why = "GPU " + gpuUtil + "%";
        if (!NeuroCfg.on("PerfProcesses")) procHit = false;
        else if (now - lastProc > 15000 || Desktop.mockProcesses != null) {
            lastProc = now;
            procHit = false;
            Set<String> names = Desktop.processNames();
            Set<String> off = new java.util.HashSet<String>();
            for (String p : NeuroCfg.get("BusyProcessesOff").split(",")) off.add(p.trim().toLowerCase(Locale.ROOT));
            for (String p : NeuroCfg.get("BusyProcesses").split(",")) {
                p = p.trim().toLowerCase(Locale.ROOT);
                if (!p.isEmpty() && !off.contains(p) && names.contains(p)) { procHit = true; procName = p; break; }
            }
        }
        if (why == null && procHit) why = procName;
        if (!NeuroCfg.on("PerfPorts")) portHit = false;
        else if (now - lastPort > 15000) {
            lastPort = now;
            portHit = false;
            for (String p : NeuroCfg.get("BusyPorts").split(",")) {
                try {
                    int port = Integer.parseInt(p.trim());
                    try (Socket s = new Socket()) { s.connect(new InetSocketAddress("127.0.0.1", port), 150); portHit = true; procName = "port " + port; break; }
                } catch (Exception e) { }
            }
        }
        if (why == null && portHit) why = procName.startsWith("port 8188") ? "ComfyUI" : procName;
        if (why == null && NeuroCfg.on("FullscreenSilent") && Desktop.foregroundFullscreen()) why = "全螢幕程式";
        busy = why != null;
        reason = why == null ? "" : why;
    }

    private static long lastIdle = 0, lastAll = 0;

    /**
     * Use of the whole processor since the last call in percent; -1 the first time.
     * Not Java's getSystemCpuLoad(): that needs a performance counter of Windows that is missing on some PCs, and then says -1 for ever.
     */
    static double cpu() {
        if (mockCpu >= 0) return mockCpu;
        try {
            WinBase.FILETIME i = new WinBase.FILETIME(), k = new WinBase.FILETIME(), u = new WinBase.FILETIME();
            if (!Kernel32.INSTANCE.GetSystemTimes(i, k, u)) return -1;
            long idle = i.toDWordLong().longValue(), all = k.toDWordLong().longValue() + u.toDWordLong().longValue();       // the time of the kernel contains the idle time
            double v = lastAll == 0 || all <= lastAll ? -1 : Math.max(0, Math.min(100, 100.0 * (1 - (idle - lastIdle) / (double) (all - lastAll))));
            lastIdle = idle;
            lastAll = all;
            return v;
        } catch (Throwable t) { return -1; }
    }

    /**
     * "use %, clock, highest clock" of a card as nvidia-smi prints it. The use alone says little: with nothing to do the card clocks down so far
     * that a moving wallpaper or a video takes half of what is left. At work it runs at 85 % of the highest clock or more.
     */
    static int gpuLoad(String line) {
        String[] p = line.split(",");
        int use = Integer.parseInt(p[0].trim());
        try { return Math.min(use, Math.round(use * Integer.parseInt(p[1].trim()) / (0.85f * Integer.parseInt(p[2].trim())))); } catch (Exception e) { return use; }      // not every card tells its clock
    }

    static int nvidiaSmi() {
        try {
            if (!nvsmiChecked) {
                nvsmiChecked = true;
                String[] cands = {"C:\\Windows\\System32\\nvidia-smi.exe", "C:\\Program Files\\NVIDIA Corporation\\NVSMI\\nvidia-smi.exe", "/usr/bin/nvidia-smi"};
                for (String c : cands) if (new File(c).exists()) { nvsmi = c; break; }
            }
            if (nvsmi == null) return -1;
            Process p = new ProcessBuilder(nvsmi, "--query-gpu=utilization.gpu,clocks.gr,clocks.max.gr", "--format=csv,noheader,nounits").redirectErrorStream(true).start();
            String line;
            int max = -1;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                while ((line = r.readLine()) != null) { try { max = Math.max(max, gpuLoad(line)); } catch (Exception e) { } }
            }
            if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroy();
            return max;
        } catch (Throwable t) { return -1; }
    }
}
