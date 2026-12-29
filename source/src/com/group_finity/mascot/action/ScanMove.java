package com.group_finity.mascot.action;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.NeuroExtras;
import com.group_finity.mascot.animation.Animation;
import com.group_finity.mascot.exception.LostGroundException;
import com.group_finity.mascot.exception.VariableException;
import com.group_finity.mascot.script.VariableMap;
import java.awt.Point;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Neuro Combined: ScanMove with partner lookup by affordance or by image set ("@Set"),
 * alternatives separated by '|', a short grace period when the target briefly stops
 * broadcasting, same-floor snapping and a "target" script variable.
 */
public class ScanMove
extends BorderedAction {
    private static final Logger log = Logger.getLogger(ScanMove.class.getName());
    private static final String PARAMETER_AFFORDANCE = "Affordance";
    public static final String PARAMETER_BEHAVIOUR = "Behaviour";
    public static final String PARAMETER_TARGETBEHAVIOUR = "TargetBehaviour";
    private static final int GRACE_TICKS = 25;
    private WeakReference<Mascot> target;
    private int lastSeen = 0;
    private boolean fired = false;

    public ScanMove(ResourceBundle schema, List<Animation> animations, VariableMap context) {
        super(schema, animations, context);
    }

    @Override
    public boolean hasNext() throws VariableException {
        if (this.getMascot().getManager() == null) {
            return super.hasNext();
        }
        if (this.fired || !super.hasNext()) {
            return false;
        }
        String spec = this.getAffordance();
        Mascot t = this.target == null ? null : this.target.get();
        if (t == null) {
            t = NeuroExtras.findTarget(this.getMascot(), spec);
            if (t == null) {
                return false;
            }
            this.target = new WeakReference<Mascot>(t);
            this.lastSeen = this.getTime();
            com.group_finity.mascot.neuro.Errand.runsTo(this.getMascot(), t);
        }
        if (t.getManager() == null || t.isDragging() || com.group_finity.mascot.neuro.Cookie.dines(t)) {        // nobody is hugged while she eats: the cookie would fall
            return false;
        }
        if (NeuroExtras.stillValid(this.getMascot(), t, spec) || com.group_finity.mascot.neuro.Errand.inTheAir(t)) {
            this.lastSeen = this.getTime();
        } else if (this.getTime() - this.lastSeen > GRACE_TICKS) {
            return false;
        }
        this.putVariable("target", t);
        return true;
    }

    @Override
    protected void tick() throws LostGroundException, VariableException {
        super.tick();
        if (this.getBorder() != null && !this.getBorder().isOn(this.getMascot().getAnchor())) {
            log.log(Level.INFO, "Lost Ground ({0},{1})", new Object[]{this.getMascot(), this});
            throw new LostGroundException();
        }
        Mascot t = this.target == null ? null : this.target.get();
        if (t == null) {
            return;
        }
        Mascot self = this.getMascot();
        int targetX = t.getAnchor().x;
        int targetY = t.getAnchor().y;
        if (self.getAnchor().x != targetX) {
            self.setLookRight(self.getAnchor().x < targetX);
        }
        if (this.getAnimation() != null) {
            this.getAnimation().next(self, this.getTime());
        }
        if (self.isLookRight() && self.getAnchor().x >= targetX || !self.isLookRight() && self.getAnchor().x <= targetX) {
            self.setAnchor(new Point(targetX, self.getAnchor().y));
        }
        if (Math.abs(self.getAnchor().y - targetY) <= 4) {
            self.setAnchor(new Point(self.getAnchor().x, targetY));
        }
        if (self.getAnchor().x == targetX && self.getAnchor().y == targetY && !t.isDragging() && t.getManager() != null) {
            String b = this.getBehavior();
            String tb = this.getTargetBehavior();
            this.fired = true;
            NeuroExtras.markBusy(self, 6000);
            NeuroExtras.markBusy(t, 6000);
            if ("Tuteling".equals(t.getImageSet())) NeuroExtras.markRest(t, 20000);                  // not thrown again at once, but it still does what the user asks for
            log.log(Level.INFO, "NeuroInteract: {0}[{1}] {2} -> {3}[{4}] {5}", new Object[]{self, self.getImageSet(), b, t, t.getImageSet(), tb});
            try {
                self.setBehavior(Main.getInstance().getConfiguration(self.getImageSet()).buildBehavior(b));
                t.setBehavior(Main.getInstance().getConfiguration(t.getImageSet()).buildBehavior(tb));
            }
            catch (Exception e) {
                log.log(Level.WARNING, "NeuroInteract failed", e);
            }
        }
    }

    private String getAffordance() throws VariableException {
        return this.eval(this.getSchema().getString(PARAMETER_AFFORDANCE), String.class, "");
    }

    private String getBehavior() throws VariableException {
        return this.eval(this.getSchema().getString(PARAMETER_BEHAVIOUR), String.class, "");
    }

    private String getTargetBehavior() throws VariableException {
        return this.eval(this.getSchema().getString(PARAMETER_TARGETBEHAVIOUR), String.class, "");
    }
}
