/*
 * Decompiled with CFR 0.152.
 */
package com.group_finity.mascot.behavior;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.action.Action;
import com.group_finity.mascot.action.ActionBase;
import com.group_finity.mascot.behavior.Behavior;
import com.group_finity.mascot.config.Configuration;
import com.group_finity.mascot.environment.MascotEnvironment;
import com.group_finity.mascot.exception.BehaviorInstantiationException;
import com.group_finity.mascot.exception.CantBeAliveException;
import com.group_finity.mascot.exception.LostGroundException;
import com.group_finity.mascot.exception.VariableException;
import com.group_finity.mascot.hotspot.Hotspot;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;

public class UserBehavior
implements Behavior {
    private static final Logger log = Logger.getLogger(UserBehavior.class.getName());
    public static final String BEHAVIOURNAME_FALL = "Fall";
    public static final String BEHAVIOURNAME_DRAGGED = "Dragged";
    public static final String BEHAVIOURNAME_THROWN = "Thrown";
    private final String name;
    private final Configuration configuration;
    private final Action action;
    private Mascot mascot;
    private boolean hidden;

    public UserBehavior(String name, Action action, Configuration configuration, boolean hidden) {
        this.name = name;
        this.configuration = configuration;
        this.action = action;
        this.hidden = hidden;
    }

    public String toString() {
        return "Behavior(" + this.getName() + ")";
    }

    @Override
    public synchronized void init(Mascot mascot) throws CantBeAliveException {
        block4: {
            this.setMascot(mascot);
            log.log(Level.INFO, "Default Behavior({0},{1})", new Object[]{this.getMascot(), this});
            com.group_finity.mascot.neuro.Errand.begins(mascot, this.getName());    // Neuro v3
            try {
                this.getAction().init(mascot);
                if (this.getAction().hasNext()) break block4;
                try {
                    mascot.setBehavior(this.getConfiguration().buildBehavior(this.getName(), mascot));
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingBehaviourErrorMessage"), e);
                }
            }
            catch (VariableException e) {
                throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("VariableEvaluationErrorMessage"), e);
            }
        }
    }

    private Configuration getConfiguration() {
        return this.configuration;
    }

    private Action getAction() {
        return this.action;
    }

    private String getName() {
        return this.name;
    }

    @Override
    public synchronized void mousePressed(MouseEvent event) throws CantBeAliveException {
        if (SwingUtilities.isLeftMouseButton(event)) {
            if (com.group_finity.mascot.neuro.Cookie.snatch(this.getMascot(), event.getPoint())) return;      // the cookie she holds
            if (com.group_finity.mascot.neuro.Petting.press(this.getMascot(), event.getPoint())) {
                return;    // Neuro v3: on the head, in whatever pose, is petting
            }
            boolean handled = false;
            if (!this.mascot.getHotspots().isEmpty() && !com.group_finity.mascot.neuro.Petting.handle(this.getMascot(), event.getPoint())) {    // Neuro v3: the back of the turtle's shell
                for (Hotspot hotspot : this.mascot.getHotspots()) {
                    if (!hotspot.contains(this.mascot, event.getPoint())) continue;
                    handled = true;
                    try {
                        this.getMascot().setCursorPosition(event.getPoint());
                        if (hotspot.getBehaviour() == null) break;
                        this.getMascot().setBehavior(this.configuration.buildBehavior(hotspot.getBehaviour()));
                        break;
                    }
                    catch (BehaviorInstantiationException e) {
                        throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingBehaviourErrorMessage") + " " + hotspot.getBehaviour(), e);
                    }
                }
            }
            if (!handled && this.action != null && this.action instanceof ActionBase) {
                try {
                    handled = ((ActionBase)this.action).isDraggable() == false;
                }
                catch (VariableException ex) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedDragActionInitialiseErrorMessage"), ex);
                }
            }
            if (!handled) {
                try {
                    this.getMascot().setBehavior(this.configuration.buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_DRAGGED)));
                    this.getMascot().setDragging(true);    // Neuro v3: at once; a click shorter than one step of the engine left it hanging on the pointer
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedDragActionInitialiseErrorMessage"), e);
                }
            }
        }
    }

    @Override
    public synchronized void mouseReleased(MouseEvent event) throws CantBeAliveException {
        if (SwingUtilities.isLeftMouseButton(event)) {
            com.group_finity.mascot.neuro.Petting.release(this.getMascot());
            if (this.getMascot().isHotspotClicked()) {
                this.getMascot().setCursorPosition(null);
            }
            if (this.getMascot().isDragging()) {
                try {
                    this.getMascot().setDragging(false);
                    com.group_finity.mascot.NeuroExtras.markUserThrow(this.getMascot());
                    this.getMascot().setBehavior(this.configuration.buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_THROWN)));
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedDropActionInitialiseErrorMessage"), e);
                }
            }
        }
    }

    @Override
    public synchronized void next() throws CantBeAliveException {
        // Neuro v3: the engine thread can be waiting for this lock while a click or the brain replaces the behaviour.
        // An outdated behaviour must not move the mascot any more (it pulled a clicked mascot back to the pointer).
        if (this.getMascot().getBehavior() != this) {
            return;
        }
        block19: {
            try {
                if (this.getAction().hasNext()) {
                    this.getAction().next();
                }
                // Neuro v3: the action may have handed the mascot a new behaviour during this tick (ScanMove starting a
                // hug / hurl / Tutel throw). Then this behaviour is over and must not pick a "next" one on top of it,
                // or the hug is replaced at once and the partner is left invisible.
                if (this.getMascot().getBehavior() != this) {
                    return;
                }
                if (com.group_finity.mascot.neuro.PutDown.step(this.getMascot(), this.getName())) {
                    return;    // Neuro v3: put down gently
                }
                if (com.group_finity.mascot.neuro.Petting.touched(this.getMascot()) && com.group_finity.mascot.neuro.Petting.hold(this.getMascot(), !this.getAction().hasNext(),
                        !(this.action instanceof ActionBase) || ((ActionBase)this.action).isDraggable())) {
                    return;    // Neuro v3: a hand is on its head
                }
                if (com.group_finity.mascot.neuro.Errand.goesOn(this.getMascot(), this.getName(), this.getAction(), !this.getAction().hasNext())) {
                    return;    // Neuro v3: it got up after a fall and goes on with what it was doing
                }
                HotspotResult hotspotIsActive = HotspotResult.INACTIVE;
                if (this.getMascot().isHotspotClicked()) {
                    if (!this.mascot.getHotspots().isEmpty()) {
                        for (Hotspot hotspot : this.mascot.getHotspots()) {
                            if (!hotspot.contains(this.mascot, this.mascot.getCursorPosition())) continue;
                            hotspotIsActive = HotspotResult.ACTIVE_NULL;
                            try {
                                if (hotspot.getBehaviour() == null) break;
                                hotspotIsActive = HotspotResult.ACTIVE;
                                this.getMascot().setBehavior(this.configuration.buildBehavior(hotspot.getBehaviour()));
                                break;
                            }
                            catch (BehaviorInstantiationException e) {
                                throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingBehaviourErrorMessage") + " " + hotspot.getBehaviour(), e);
                            }
                        }
                    }
                    if (hotspotIsActive == HotspotResult.INACTIVE) {
                        this.getMascot().setCursorPosition(null);
                    }
                }
                if (hotspotIsActive == HotspotResult.ACTIVE) break block19;
                if (this.getAction().hasNext()) {
                    if (!(this.getMascot().getBounds().getX() + this.getMascot().getBounds().getWidth() <= (double)this.getEnvironment().getScreen().getLeft()) && !((double)this.getEnvironment().getScreen().getRight() <= this.getMascot().getBounds().getX()) && !((double)this.getEnvironment().getScreen().getBottom() <= this.getMascot().getBounds().getY())) break block19;
                    log.log(Level.INFO, "Out of the screen bounds({0},{1})", new Object[]{this.getMascot(), this});
                    if (!com.group_finity.mascot.neuro.Screens.fixed() && Boolean.parseBoolean(Main.getInstance().getProperties().getProperty("Multiscreen", "true"))) {
                        this.getMascot().setAnchor(new Point((int)(Math.random() * (double)(this.getEnvironment().getScreen().getRight() - this.getEnvironment().getScreen().getLeft())) + this.getEnvironment().getScreen().getLeft(), this.getEnvironment().getScreen().getTop() - 256));
                    } else {
                        this.getMascot().setAnchor(new Point((int)(Math.random() * (double)(this.getEnvironment().getWorkArea().getRight() - this.getEnvironment().getWorkArea().getLeft())) + this.getEnvironment().getWorkArea().getLeft(), this.getEnvironment().getWorkArea().getTop() - 256));
                    }
                    try {
                        this.getMascot().setBehavior(this.getConfiguration().buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_FALL)));
                        break block19;
                    }
                    catch (BehaviorInstantiationException e) {
                        throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedFallingActionInitialiseErrorMessage"), e);
                    }
                }
                log.log(Level.INFO, "Completed Behavior ({0},{1})", new Object[]{this.getMascot(), this});
                try {
                    this.getMascot().setBehavior(this.getConfiguration().buildBehavior(this.getName(), this.getMascot()));
                }
                catch (BehaviorInstantiationException e) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedInitialiseFollowingActionsErrorMessage"), e);
                }
            }
            catch (LostGroundException e) {
                if (this.getMascot().getBehavior() != this) {
                    return;    // Neuro v3: replaced meanwhile, so don't make the new behaviour fall
                }
                log.log(Level.INFO, "Lost Ground ({0},{1})", new Object[]{this.getMascot(), this});
                try {
                    this.getMascot().setCursorPosition(null);
                    this.getMascot().setDragging(false);
                    com.group_finity.mascot.neuro.Errand.fell(this.getMascot(), this.getName());    // Neuro v3
                    this.getMascot().setBehavior(this.configuration.buildBehavior(this.configuration.getSchema().getString(BEHAVIOURNAME_FALL)));
                }
                catch (BehaviorInstantiationException ex) {
                    throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("FailedFallingActionInitialiseErrorMessage"), e);
                }
            }
            catch (VariableException e) {
                throw new CantBeAliveException(Main.getInstance().getLanguageBundle().getString("VariableEvaluationErrorMessage"), e);
            }
        }
    }

    private void setMascot(Mascot mascot) {
        this.mascot = mascot;
    }

    private Mascot getMascot() {
        return this.mascot;
    }

    protected MascotEnvironment getEnvironment() {
        return this.getMascot().getEnvironment();
    }

    @Override
    public boolean isHidden() {
        return this.hidden;
    }

    private static enum HotspotResult {
        INACTIVE,
        ACTIVE_NULL,
        ACTIVE;

    }
}

