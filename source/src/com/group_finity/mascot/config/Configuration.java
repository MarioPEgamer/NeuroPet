/*
 * Decompiled with CFR 0.152.
 */
package com.group_finity.mascot.config;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.Mascot;
import com.group_finity.mascot.action.Action;
import com.group_finity.mascot.behavior.Behavior;
import com.group_finity.mascot.config.ActionBuilder;
import com.group_finity.mascot.config.BehaviorBuilder;
import com.group_finity.mascot.config.Entry;
import com.group_finity.mascot.exception.ActionInstantiationException;
import com.group_finity.mascot.exception.BehaviorInstantiationException;
import com.group_finity.mascot.exception.ConfigurationException;
import com.group_finity.mascot.exception.VariableException;
import com.group_finity.mascot.script.VariableMap;
import com.joconner.i18n.Utf8ResourceBundleControl;
import java.awt.Point;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public class Configuration {
    private static final Logger log = Logger.getLogger(Configuration.class.getName());
    private final Map<String, String> constants = new LinkedHashMap<String, String>(2);
    private final Map<String, ActionBuilder> actionBuilders = new LinkedHashMap<String, ActionBuilder>();
    private final Map<String, BehaviorBuilder> behaviorBuilders = new LinkedHashMap<String, BehaviorBuilder>();
    private ResourceBundle schema;

    public void load(Entry configurationNode, String imageSet) throws IOException, ConfigurationException {
        Locale locale;
        log.log(Level.INFO, "Start Reading Configuration File...");
        Utf8ResourceBundleControl utf8Control = new Utf8ResourceBundleControl(false);
        if (configurationNode.hasChild("\u52d5\u4f5c\u30ea\u30b9\u30c8") || configurationNode.hasChild("\u884c\u52d5\u30ea\u30b9\u30c8")) {
            log.log(Level.INFO, "Using ja-JP schema");
            locale = Locale.forLanguageTag("ja-JP");
        } else {
            log.log(Level.INFO, "Using en-US schema");
            locale = Locale.forLanguageTag("en-US");
        }
        File file = new File("./conf");
        URL[] urls = new URL[]{file.toURI().toURL()};
        try (URLClassLoader loader = new URLClassLoader(urls);){
            this.schema = ResourceBundle.getBundle("schema", locale, loader, utf8Control);
        }
        for (Entry constant : configurationNode.selectChildren(this.schema.getString("Constant"))) {
            this.getConstants().put(constant.getAttribute(this.schema.getString("Name")), constant.getAttribute(this.schema.getString("Value")));
        }
        for (Entry list : configurationNode.selectChildren(this.schema.getString("ActionList"))) {
            log.log(Level.INFO, "Action List...");
            for (Entry node : list.selectChildren(this.schema.getString("Action"))) {
                ActionBuilder action = new ActionBuilder(this, node, imageSet);
                if (this.getActionBuilders().containsKey(action.getName())) {
                    throw new ConfigurationException(Main.getInstance().getLanguageBundle().getString("DuplicateActionErrorMessage") + ": " + action.getName());
                }
                this.getActionBuilders().put(action.getName(), action);
            }
        }
        for (Entry list : configurationNode.selectChildren(this.schema.getString("BehaviourList"))) {
            log.log(Level.INFO, "Behavior List...");
            this.loadBehaviors(list, new ArrayList<String>());
        }
        log.log(Level.INFO, "Configuration loaded successfully");
    }

    private void loadBehaviors(Entry list, List<String> conditions) {
        for (Entry node : list.getChildren()) {
            if (node.getName().equals(this.schema.getString("Condition"))) {
                ArrayList<String> newConditions = new ArrayList<String>(conditions);
                newConditions.add(node.getAttribute(this.schema.getString("Condition")));
                this.loadBehaviors(node, newConditions);
                continue;
            }
            if (!node.getName().equals(this.schema.getString("Behaviour"))) continue;
            BehaviorBuilder behavior = new BehaviorBuilder(this, node, conditions);
            this.getBehaviorBuilders().put(behavior.getName(), behavior);
        }
    }

    public Action buildAction(String name, Map<String, String> params) throws ActionInstantiationException {
        ActionBuilder factory = this.actionBuilders.get(name);
        if (factory == null) {
            throw new ActionInstantiationException(Main.getInstance().getLanguageBundle().getString("NoCorrespondingActionFoundErrorMessage") + ": " + name);
        }
        return factory.buildAction(params);
    }

    public void validate() throws ConfigurationException {
        for (ActionBuilder actionBuilder : this.getActionBuilders().values()) {
            actionBuilder.validate();
        }
        for (BehaviorBuilder behaviorBuilder : this.getBehaviorBuilders().values()) {
            behaviorBuilder.validate();
        }
    }

    public Behavior buildBehavior(String previousName, Mascot mascot) throws BehaviorInstantiationException {
        VariableMap context = new VariableMap();
        context.putAll(this.getConstants());
        context.put("mascot", (Object)mascot);
        ArrayList<BehaviorBuilder> candidates = new ArrayList<BehaviorBuilder>();
        ArrayList<Double> weights = new ArrayList<Double>();
        double totalFrequency = 0.0;
        BehaviorBuilder prev = previousName == null ? null : this.getBehaviorBuilders().get(previousName);
        if (prev == null || prev.isNextAdditive()) {
            for (BehaviorBuilder behaviorFactory : this.getBehaviorBuilders().values()) {
                try {
                    if (!behaviorFactory.isEffective(context)) continue;
                    double w = com.group_finity.mascot.NeuroExtras.weight(behaviorFactory.getName(), behaviorFactory.getFrequency(), previousName, mascot);
                    candidates.add(behaviorFactory);
                    weights.add(w);
                    totalFrequency += w;
                }
                catch (VariableException e) {
                    log.log(Level.WARNING, "An error occurred calculating the frequency of the action", e);
                }
            }
        }
        if (prev != null) {
            for (BehaviorBuilder behaviorFactory : prev.getNextBehaviorBuilders()) {
                try {
                    if (!behaviorFactory.isEffective(context)) continue;
                    double w = com.group_finity.mascot.NeuroExtras.weight(behaviorFactory.getName(), behaviorFactory.getFrequency(), previousName, mascot);
                    candidates.add(behaviorFactory);
                    weights.add(w);
                    totalFrequency += w;
                }
                catch (VariableException e) {
                    log.log(Level.WARNING, "An error occurred calculating the frequency of the behavior", e);
                }
            }
        }
        if (totalFrequency <= 0.0) {
            if (!com.group_finity.mascot.neuro.Screens.fixed() && Boolean.parseBoolean(Main.getInstance().getProperties().getProperty("Multiscreen", "true"))) {
                mascot.setAnchor(new Point((int)(Math.random() * (double)(mascot.getEnvironment().getScreen().getRight() - mascot.getEnvironment().getScreen().getLeft())) + mascot.getEnvironment().getScreen().getLeft(), mascot.getEnvironment().getScreen().getTop() - 256));
            } else {
                mascot.setAnchor(new Point((int)(Math.random() * (double)(mascot.getEnvironment().getWorkArea().getRight() - mascot.getEnvironment().getWorkArea().getLeft())) + mascot.getEnvironment().getWorkArea().getLeft(), mascot.getEnvironment().getWorkArea().getTop() - 256));
            }
            return this.buildBehavior(this.schema.getString("Fall"));
        }
        double random = Math.random() * totalFrequency;
        BehaviorBuilder last = null;
        for (int i = 0; i < candidates.size(); i++) {
            if (weights.get(i) <= 0.0) continue;
            last = candidates.get(i);
            if (!((random -= weights.get(i)) < 0.0)) continue;
            return last.buildBehavior();
        }
        return last.buildBehavior();
    }

    /** Neuro Combined: first Condition of a behavior (including enclosing Condition blocks) that is false for this mascot, or null. Fails open. */
    public String failedCondition(String name, Mascot mascot) {
        try {
            BehaviorBuilder b = this.getBehaviorBuilders().get(name);
            if (b == null) return null;
            VariableMap context = new VariableMap();
            context.putAll(this.getConstants());
            context.put("mascot", (Object)mascot);
            java.lang.reflect.Method gm = BehaviorBuilder.class.getDeclaredMethod("getConditions");
            gm.setAccessible(true);
            for (Object o : (List<?>)gm.invoke(b)) {
                String c = (String)o;
                if (c == null || c.trim().isEmpty()) continue;
                Object v = com.group_finity.mascot.script.Variable.parse(c).get(context);
                if (v instanceof Boolean && !((Boolean)v).booleanValue()) return c;
            }
        } catch (Throwable t) {
            return null;
        }
        return null;
    }

    public Behavior buildBehavior(String name) throws BehaviorInstantiationException {
        if (this.behaviorBuilders.containsKey(name)) {
            return this.getBehaviorBuilders().get(name).buildBehavior();
        }
        throw new BehaviorInstantiationException(Main.getInstance().getLanguageBundle().getString("NoBehaviourFoundErrorMessage") + " (" + name + ")");
    }

    private Map<String, String> getConstants() {
        return this.constants;
    }

    Map<String, ActionBuilder> getActionBuilders() {
        return this.actionBuilders;
    }

    private Map<String, BehaviorBuilder> getBehaviorBuilders() {
        return this.behaviorBuilders;
    }

    public Set<String> getBehaviorNames() {
        return this.behaviorBuilders.keySet();
    }

    public ResourceBundle getSchema() {
        return this.schema;
    }
}

