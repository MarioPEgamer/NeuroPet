package com.group_finity.mascot.neuro;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** Which day and what time of day it is: some lines and talks belong to one ([Neuron.when.xmas], [Chat.when.xmas]). */
final class Days {
    private Days() {}

    /** Test hook: replaces the clock. */
    static volatile Date mock = null;

    /** The first day of the Lunar New Year. */
    private static final int[][] LUNAR = {{2026, 2, 17}, {2027, 2, 6}, {2028, 1, 26}, {2029, 2, 13}, {2030, 2, 3}, {2031, 1, 23}, {2032, 2, 11}, {2033, 1, 31}, {2034, 2, 19}, {2035, 2, 8}};

    static Calendar now() {
        Calendar c = Calendar.getInstance();
        if (mock != null) c.setTime(mock);
        return c;
    }

    /** The special days it is (mostly none). */
    static List<String> special(Calendar c) {
        List<String> l = new ArrayList<String>();
        int day = (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
        if (day == 1224 || day == 1225) l.add("xmas");
        if (day == 1231 && c.get(Calendar.HOUR_OF_DAY) >= 18 || day == 101) l.add("newyear");
        if (day == 1231 && c.get(Calendar.HOUR_OF_DAY) >= 18) l.add("eve");
        if (day == 1031) l.add("halloween");
        if (day == 214) l.add("valentine");
        for (int[] d : LUNAR) {
            if (d[0] != c.get(Calendar.YEAR)) continue;
            Calendar first = (Calendar) c.clone();
            first.set(d[0], d[1] - 1, d[2]);
            int n = c.get(Calendar.DAY_OF_YEAR) - first.get(Calendar.DAY_OF_YEAR);          // from the evening before to the fifth day
            if (n >= 0 && n <= 4 || n == -1 && c.get(Calendar.HOUR_OF_DAY) >= 16) l.add("lunar");
        }
        return l;
    }

    /** The day of the week and the time of day, as far as there is something to say about it. */
    static List<String> usual(Calendar c) {
        List<String> l = new ArrayList<String>();
        int min = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), day = c.get(Calendar.DAY_OF_WEEK);
        if (min >= 23 * 60 + 30 || min < 5 * 60) { l.add("late"); return l; }
        if (day == Calendar.FRIDAY) l.add("friday");
        else if (day == Calendar.MONDAY) l.add("monday");
        else if (day == Calendar.SATURDAY || day == Calendar.SUNDAY) l.add("weekend");
        if (min >= 11 * 60 + 30 && min < 13 * 60 + 30) l.add("noon");
        else if (min >= 13 * 60 + 30 && min < 17 * 60 + 30) l.add("afternoon");
        else if (min >= 18 * 60 + 30 && min < 22 * 60) l.add("evening");
        return l;
    }
}
