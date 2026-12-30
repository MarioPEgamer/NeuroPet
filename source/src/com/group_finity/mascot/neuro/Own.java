package com.group_finity.mascot.neuro;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import java.io.File;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Programs that came together with the pet, in its own folder, so that nothing else has to be installed:
 *   ai             Ollama (only what it needs for the processor) with the small model
 *   voice_engine   the voice for lines without a recording
 * Each of them may be missing.
 */
final class Own {
    private static final Logger log = Logger.getLogger(Own.class.getName());
    private interface Kernel extends StdCallLibrary {
        Pointer CreateJobObjectW(Pointer security, WString name);
        boolean SetInformationJobObject(Pointer job, int what, Pointer info, int size);
        boolean AssignProcessToJobObject(Pointer job, Pointer process);
        boolean TerminateJobObject(Pointer job, int code);
        boolean CloseHandle(Pointer h);
    }
    private static Kernel kernel = null;
    private static Pointer job = null;                                 // stays open: when the pet is gone, also when it was killed, Windows closes it and ends everything in it

    private Own() {}

    /** In the folder of the pet, with its whole path. */
    static File file(String name) { return new File(name).getAbsoluteFile().toPath().normalize().toFile(); }

    /** This program, and what it starts itself, ends together with the pet, and leaves the processor to others first. */
    static synchronized void tie(Process p) {
        if (!Desktop.WIN) return;
        try {
            if (Native.POINTER_SIZE != 8) return;
            if (kernel == null) kernel = Native.load("kernel32", Kernel.class);
            if (job == null) {
                Memory m = new Memory(144);                            // JOBOBJECT_EXTENDED_LIMIT_INFORMATION
                m.clear();
                m.setInt(16, 0x2000 | 0x20);                           // LimitFlags: KILL_ON_JOB_CLOSE, PRIORITY_CLASS
                m.setInt(56, 0x4000);                                  // PriorityClass: below normal
                Pointer j = kernel.CreateJobObjectW(null, null);
                if (j == null || !kernel.SetInformationJobObject(j, 9, m, 144)) { log.warning("no job object"); return; }
                job = j;
            }
            java.lang.reflect.Field f = p.getClass().getDeclaredField("handle");
            f.setAccessible(true);
            if (!kernel.AssignProcessToJobObject(job, new Pointer(f.getLong(p)))) log.warning("not tied to the pet");
        } catch (Throwable t) { log.log(Level.WARNING, "tie", t); }
    }

    /** Ends everything that was tied. */
    static synchronized void end() {
        try { if (job != null) { kernel.TerminateJobObject(job, 0); kernel.CloseHandle(job); } } catch (Throwable t) { log.log(Level.WARNING, "end", t); }
        job = null;
    }
}
