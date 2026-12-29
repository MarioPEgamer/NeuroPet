package com.group_finity.mascot.environment;

import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;

/** Pure monitor geometry for the Linux generic backend. Anchors include floor/wall edges. */
public final class MonitorGeometry {
    public enum Side { TOP, BOTTOM, LEFT, RIGHT }

    private MonitorGeometry() {}

    public static Rectangle bounds(List<Rectangle> monitors) {
        Rectangle result = null;
        for (Rectangle r : monitors) {
            if (r.width <= 0 || r.height <= 0) continue;
            result = result == null ? new Rectangle(r) : result.union(r);
        }
        return result == null ? new Rectangle() : result;
    }

    public static Rectangle workArea(Rectangle screen, Insets insets) {
        int left = Math.max(0, insets.left), right = Math.max(0, insets.right);
        int top = Math.max(0, insets.top), bottom = Math.max(0, insets.bottom);
        if (left + right >= screen.width || top + bottom >= screen.height) return new Rectangle(screen);
        return new Rectangle(screen.x + left, screen.y + top,
                screen.width - left - right, screen.height - top - bottom);
    }

    public static boolean contains(Rectangle r, Point p) {
        return r.width > 0 && r.height > 0 && p.x >= r.x && p.x <= r.x + r.width
                && p.y >= r.y && p.y <= r.y + r.height;
    }

    public static boolean containsAny(List<Rectangle> monitors, Point point) {
        for (Rectangle r : monitors) if (contains(r, point)) return true;
        return false;
    }

    /** Recover gap anchors, or anchors stranded by a layout change. Preserve intentional offscreen falling. */
    public static Point recover(List<Rectangle> monitors, Rectangle desktop, Point anchor,
                                int previous, int primary, boolean multiscreen, boolean layoutChanged) {
        if (monitors.isEmpty() || (anchor.x == -4000 && anchor.y == -4000)
                || containsAny(monitors, anchor)) return anchor;
        if (!layoutChanged && !contains(desktop, anchor)) return anchor;
        return clamp(monitors.get(select(monitors, anchor, previous, primary, multiscreen)), anchor);
    }

    public static Point clamp(Rectangle r, Point p) {
        return new Point(Math.max(r.x, Math.min(r.x + r.width, p.x)),
                Math.max(r.y, Math.min(r.y + r.height, p.y)));
    }

    /** Prefer a current monitor at shared edges; otherwise find a containing or nearest real monitor. */
    public static int select(List<Rectangle> monitors, Point anchor, int previous, int primary, boolean multiscreen) {
        if (monitors.isEmpty()) return -1;
        if (primary < 0 || primary >= monitors.size()) primary = 0;
        if (previous >= 0 && previous < monitors.size()
                && (!multiscreen || contains(monitors.get(previous), anchor))) return previous;
        if (contains(monitors.get(primary), anchor)) return primary;
        for (int i = 0; i < monitors.size(); i++) if (contains(monitors.get(i), anchor)) return i;

        // A new mascot's engine sentinel is deliberately offscreen; start on the primary.
        if (anchor.x == -4000 && anchor.y == -4000) return primary;
        int best = primary;
        double distance = anchor.distanceSq(clamp(monitors.get(primary), anchor));
        for (int i = 0; i < monitors.size(); i++) {
            double d = anchor.distanceSq(clamp(monitors.get(i), anchor));
            if (d < distance) { best = i; distance = d; }
        }
        return best;
    }

    /** Only the overlapping portion of a shared edge is a traversable seam. */
    public static boolean opens(List<Rectangle> monitors, Rectangle selected, Point p, Side side) {
        if ((side == Side.TOP || side == Side.BOTTOM)
                && (p.x < selected.x || p.x >= selected.x + selected.width)) return false;
        if ((side == Side.LEFT || side == Side.RIGHT)
                && (p.y < selected.y || p.y >= selected.y + selected.height)) return false;
        for (Rectangle other : monitors) {
            if (other.equals(selected)) continue; // mirrored displays are not additional space
            switch (side) {
                case TOP:
                    if (p.y == selected.y && other.y < p.y && other.y + other.height >= p.y
                            && p.x >= other.x && p.x < other.x + other.width) return true;
                    break;
                case BOTTOM:
                    if (p.y == selected.y + selected.height && other.y <= p.y && other.y + other.height > p.y
                            && p.x >= other.x && p.x < other.x + other.width) return true;
                    break;
                case LEFT:
                    if (p.x == selected.x && other.x < p.x && other.x + other.width >= p.x
                            && p.y >= other.y && p.y < other.y + other.height) return true;
                    break;
                case RIGHT:
                    if (p.x == selected.x + selected.width && other.x <= p.x && other.x + other.width > p.x
                            && p.y >= other.y && p.y < other.y + other.height) return true;
                    break;
            }
        }
        return false;
    }
}
