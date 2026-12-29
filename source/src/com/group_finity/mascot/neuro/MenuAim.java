package com.group_finity.mascot.neuro;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.plaf.InsetsUIResource;

/**
 * "Menu aim" (prediction cone) for every Swing popup menu in the app.
 * <p>
 * While a submenu is open and the pointer moves from its parent item towards it, the pointer usually crosses other items
 * of the parent menu; Swing would then switch to (or close) the submenu. Here, mouse-enter / move events on the parent
 * menu's other items are held back while the pointer is inside the triangle (cone) between where it was and the submenu's
 * near edge. If the pointer then rests on such an item for {@link #REST_MS}, the item is selected after all.
 */
public final class MenuAim extends EventQueue {
    private static final Logger log = Logger.getLogger(MenuAim.class.getName());
    static final int REST_MS = 300;
    private static volatile boolean installed = false;

    private Point last, prev;
    private long lastAt;
    private final Set<AWTEvent> synthetic = Collections.newSetFromMap(new IdentityHashMap<AWTEvent, Boolean>());
    private Timer restTimer;
    private JMenuItem pendingItem;
    private Component pendingSrc;

    private MenuAim() {}

    /** Installs the cone once and makes menu rows a little taller (easier to hit). */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        try {
            Toolkit.getDefaultToolkit().getSystemEventQueue().push(new MenuAim());
            SwingUtilities.invokeLater(() -> {
                try {
                    for (String k : new String[]{"MenuItem.margin", "Menu.margin", "CheckBoxMenuItem.margin", "RadioButtonMenuItem.margin"})
                        UIManager.put(k, new InsetsUIResource(5, 6, 5, 10));
                    UIManager.put("Menu.submenuPopupOffsetX", 0);
                } catch (Throwable t) { }
            });
        } catch (Throwable t) {
            log.log(Level.WARNING, "menu aim", t);
        }
    }

    @Override
    protected void dispatchEvent(AWTEvent e) {
        try {
            if (e instanceof MouseEvent && !synthetic.remove(e) && hold((MouseEvent) e)) return;
        } catch (Throwable t) { /* never break input */ }
        super.dispatchEvent(e);
    }

    /**
     * True = swallow this event for now.
     * <p>
     * A heavyweight popup (the mascot menu) gets its mouse events addressed to its window; Java works out which item is
     * under the pointer only later, inside the window, and that step never comes back through the event queue. So the
     * item under the pointer is looked up here from the window, and the whole move is held back while it heads for the
     * submenu. For lightweight popups the events arrive addressed to the item itself.
     */
    private boolean hold(MouseEvent me) {
        int id = me.getID();
        if (id != MouseEvent.MOUSE_MOVED && id != MouseEvent.MOUSE_ENTERED && id != MouseEvent.MOUSE_DRAGGED) return false;
        Point p = me.getLocationOnScreen();
        if (id != MouseEvent.MOUSE_ENTERED) {
            if (last == null || !last.equals(p)) { prev = last; last = p; lastAt = System.currentTimeMillis(); }
        }
        Component src = me.getComponent();
        if (src == null) return false;
        Component deep = src;
        if (!(src instanceof JMenuItem) && src instanceof java.awt.Container) {
            deep = SwingUtilities.getDeepestComponentAt(src, me.getX(), me.getY());
        }
        JMenuItem item = deep instanceof JMenuItem ? (JMenuItem) deep
            : deep == null ? null : (JMenuItem) SwingUtilities.getAncestorOfClass(JMenuItem.class, deep);
        if (item == null || !(item.getParent() instanceof JPopupMenu)) { if (src != pendingSrc) cancelPending(); return false; }
        JPopupMenu parent = (JPopupMenu) item.getParent();
        JMenu open = openSubmenuOf(parent);
        if (open == null || open == item) { cancelPending(); return false; }
        JPopupMenu sub = open.getPopupMenu();
        if (sub == null || !sub.isShowing()) return false;
        Point from = prev != null ? prev : last;
        if (from == null || !inCone(from, p, sub)) { cancelPending(); return false; }
        // heading for the submenu: hold the event; select the item only if the pointer rests here
        armRest(item, src);
        return true;
    }

    /** The submenu currently open from this popup, if any. */
    private static JMenu openSubmenuOf(JPopupMenu popup) {
        MenuElement[] path = MenuSelectionManager.defaultManager().getSelectedPath();
        for (int i = 0; i + 1 < path.length; i++) {
            if (path[i] == popup && path[i + 1] instanceof JMenu) {
                JMenu m = (JMenu) path[i + 1];
                if (m.isPopupMenuVisible()) return m;
            }
        }
        return null;
    }

    /** Is p inside the triangle from 'from' to the submenu's near vertical edge (with a little slack)? */
    static boolean inCone(Point from, Point p, JPopupMenu sub) {
        Rectangle r = new Rectangle(sub.getLocationOnScreen(), sub.getSize());
        if (r.contains(p)) return false;
        boolean right = r.x >= from.x;          // submenu to the right of where we came from
        int edgeX = right ? r.x : r.x + r.width;
        int slack = 6;
        Polygon cone = new Polygon();
        cone.addPoint(from.x + (right ? -slack : slack), from.y);
        cone.addPoint(edgeX, r.y - 40);
        cone.addPoint(edgeX, r.y + r.height + 40);
        // moving away from the submenu horizontally means the user changed their mind
        if (right ? p.x < from.x - 2 : p.x > from.x + 2) return false;
        return cone.contains(p);
    }

    private void armRest(final JMenuItem item, final Component src) {
        pendingItem = item;
        pendingSrc = src;
        if (restTimer == null) {
            restTimer = new Timer(REST_MS, ev -> fireRest());
            restTimer.setRepeats(false);
        }
        restTimer.restart();
    }

    /** The pointer stopped on an item for a moment: let it have the item after all. */
    private void fireRest() {
        JMenuItem item = pendingItem;
        Component src = pendingSrc;
        if (item == null || src == null || !item.isShowing()) { cancelPending(); return; }
        if (System.currentTimeMillis() - lastAt < REST_MS - 40) { restTimer.restart(); return; }  // still moving
        pendingItem = null;
        pendingSrc = null;
        java.awt.PointerInfo pi = java.awt.MouseInfo.getPointerInfo();
        if (pi == null) return;
        Point mouse = pi.getLocation();
        Point onItem = new Point(mouse);
        SwingUtilities.convertPointFromScreen(onItem, item);
        if (!item.contains(onItem)) return;
        Point local = new Point(mouse);
        SwingUtilities.convertPointFromScreen(local, src);
        // the item itself (lightweight popup) needs an "entered"; a popup window needs a fresh "moved" to work it out
        int id = src instanceof JMenuItem ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_MOVED;
        MouseEvent ev = new MouseEvent(src, id, System.currentTimeMillis(), 0, local.x, local.y, mouse.x, mouse.y, 0, false, MouseEvent.NOBUTTON);
        synthetic.add(ev);
        postEvent(ev);
    }

    private void cancelPending() {
        pendingItem = null;
        pendingSrc = null;
        if (restTimer != null) restTimer.stop();
    }
}
