package com.group_finity.mascot.action;

/** Neuro v3: what a combined motion is at just now (its parts are not visible from other packages). */
public final class Inner {
    private Inner() {}
    public static Action of(Action a) {
        for (int k = 0; k < 12 && a instanceof ComplexAction; k++) {
            ComplexAction c = (ComplexAction) a;
            if (c.getActions() == null || c.getCurrentAction() >= c.getActions().length) return a;
            a = c.getAction();
        }
        return a;
    }
}
