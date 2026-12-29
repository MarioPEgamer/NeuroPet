package com.group_finity.mascot.environment;

import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;

public final class MonitorGeometryTest {
    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }

    public static void main(String[] args) {
        Rectangle upper = new Rectangle(0, 0, 3440, 1440);
        Rectangle lower = new Rectangle(749, 1440, 1920, 1080);
        List<Rectangle> stacked = Arrays.asList(upper, lower);
        Rectangle desktop = MonitorGeometry.bounds(stacked);

        check(desktop.equals(new Rectangle(0, 0, 3440, 2520)), "global bounds");
        check(!MonitorGeometry.containsAny(stacked, new Point(100, 2000)), "left gap is not a monitor");
        check(!MonitorGeometry.containsAny(stacked, new Point(3200, 2000)), "right gap is not a monitor");
        check(MonitorGeometry.select(stacked, new Point(1000, 100), 1, 1, true) == 0, "upper monitor");
        check(MonitorGeometry.select(stacked, new Point(1000, 1500), 0, 1, true) == 1, "lower monitor");
        check(MonitorGeometry.select(stacked, new Point(1000, 1440), 0, 1, true) == 0, "keep current on seam");
        check(MonitorGeometry.select(stacked, new Point(1000, 1440), 1, 1, true) == 1, "keep lower on seam");
        check(MonitorGeometry.select(stacked, new Point(-4000, -4000), -1, 1, true) == 1, "primary startup");
        check(MonitorGeometry.select(stacked, new Point(1000, 1500), 0, 1, false) == 0, "single-monitor setting");
        check(MonitorGeometry.opens(stacked, upper, new Point(1000, 1440), MonitorGeometry.Side.BOTTOM), "open overlap");
        check(MonitorGeometry.opens(stacked, lower, new Point(1000, 1440), MonitorGeometry.Side.TOP), "open reverse seam");
        check(!MonitorGeometry.opens(stacked, upper, new Point(100, 1440), MonitorGeometry.Side.BOTTOM), "left shoulder floor");
        check(!MonitorGeometry.opens(stacked, upper, new Point(3000, 1440), MonitorGeometry.Side.BOTTOM), "right shoulder floor");
        check(!MonitorGeometry.opens(stacked, lower, new Point(1000, 2520), MonitorGeometry.Side.BOTTOM), "real bottom");
        check(MonitorGeometry.recover(stacked, desktop, new Point(100, 1500), 0, 1, true, false)
                .equals(new Point(100, 1440)), "snap near upper floor");
        check(MonitorGeometry.recover(stacked, desktop, new Point(700, 2000), 0, 1, true, false)
                .equals(new Point(749, 2000)), "snap near lower wall");
        check(MonitorGeometry.recover(stacked, desktop, new Point(1000, -50), 0, 1, true, false)
                .equals(new Point(1000, -50)), "preserve offscreen falling");
        check(MonitorGeometry.recover(Arrays.asList(lower), lower, new Point(100, 100), -1, 0, true, true)
                .equals(new Point(749, 1440)), "recover disconnected screen");

        Rectangle left = new Rectangle(-1920, 0, 1920, 1080);
        Rectangle right = new Rectangle(0, 0, 2560, 1440);
        List<Rectangle> sideBySide = Arrays.asList(left, right);
        check(MonitorGeometry.bounds(sideBySide).equals(new Rectangle(-1920, 0, 4480, 1440)), "negative positions");
        check(MonitorGeometry.opens(sideBySide, left, new Point(0, 500), MonitorGeometry.Side.RIGHT), "side-by-side seam");
        check(!MonitorGeometry.opens(sideBySide, right, new Point(0, 1200), MonitorGeometry.Side.LEFT), "offset wall");
        check(MonitorGeometry.bounds(Arrays.asList(new Rectangle(800, 600, 400, 300)))
                .equals(new Rectangle(800, 600, 400, 300)), "no fake origin");
        Rectangle reserved = MonitorGeometry.workArea(lower, new Insets(0, 0, 40, 0));
        check(reserved.equals(new Rectangle(749, 1440, 1920, 1040)), "panel inset");
        Rectangle panelOnSeam = MonitorGeometry.workArea(lower, new Insets(30, 0, 0, 0));
        check(!MonitorGeometry.opens(Arrays.asList(upper, panelOnSeam), upper, new Point(1000,1440),
                MonitorGeometry.Side.BOTTOM), "reserved panel closes seam");
        check(!MonitorGeometry.opens(Arrays.asList(upper, new Rectangle(3440,1440,200,200)), upper,
                new Point(3440,1440), MonitorGeometry.Side.RIGHT), "corner contact is not a seam");
        System.out.println("Monitor geometry tests passed");
    }
}
