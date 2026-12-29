/*
 * Neuro v3 engine fix: InstantAction.init() already applies the offset, so the scaling has to be read first.
 * The original read it afterwards, so every offset was multiplied by 0: nobody could let go of a wall, reach the ceiling or run to the mouse from there.
 */
package com.group_finity.mascot.action;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.exception.VariableException;
import com.group_finity.mascot.script.VariableMap;
import java.awt.Point;
import java.util.ResourceBundle;
import java.util.logging.Logger;

public class Offset
extends InstantAction {
    private static final Logger log = Logger.getLogger(Offset.class.getName());
    public static final String PARAMETER_OFFSETX = "X";
    private static final int DEFAULT_OFFSETX = 0;
    public static final String PARAMETER_OFFSETY = "Y";
    private static final int DEFAULT_OFFSETY = 0;
    private double scaling;

    public Offset(ResourceBundle schema, VariableMap context) {
        super(schema, context);
    }

    @Override
    public void init(Mascot mascot) throws VariableException {
        this.scaling = Double.parseDouble(Main.getInstance().getProperties().getProperty("Scaling", "1.0"));
        super.init(mascot);
    }

    @Override
    protected void apply() throws VariableException {
        this.getMascot().setAnchor(new Point(this.getMascot().getAnchor().x + (int)((double)this.getOffsetX() * this.scaling), this.getMascot().getAnchor().y + (int)((double)this.getOffsetY() * this.scaling)));
    }

    private int getOffsetX() throws VariableException {
        return this.eval(this.getSchema().getString(PARAMETER_OFFSETX), Number.class, DEFAULT_OFFSETX).intValue();
    }

    private int getOffsetY() throws VariableException {
        return this.eval(this.getSchema().getString(PARAMETER_OFFSETY), Number.class, DEFAULT_OFFSETY).intValue();
    }
}
