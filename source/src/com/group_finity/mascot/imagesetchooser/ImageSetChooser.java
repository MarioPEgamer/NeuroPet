/*
 * Decompiled with CFR 0.152.
 */
package com.group_finity.mascot.imagesetchooser;

import com.group_finity.mascot.Main;
import com.group_finity.mascot.imagesetchooser.ImageSetChooserPanel;
import com.group_finity.mascot.imagesetchooser.ShimejiList;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.BoxLayout;
import javax.swing.DefaultListSelectionModel;
import javax.swing.GroupLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.LayoutStyle;

public class ImageSetChooser
extends JDialog {
    private static final String configFile = "./conf/settings.properties";
    private static final String topDir = "./img";
    private final ArrayList<String> imageSets = new ArrayList();
    private boolean closeProgram = true;
    private boolean selectAllSets = false;
    private JButton cancelButton;
    private JLabel clearAllLabel;
    private JLabel jLabel1;
    private JList<ImageSetChooserPanel> jList1;
    private JList<ImageSetChooserPanel> jList2;
    private JPanel jPanel1;
    private JPanel jPanel2;
    private JPanel jPanel4;
    private JScrollPane jScrollPane1;
    private JLabel selectAllLabel;
    private JLabel slashLabel;
    private JButton useAllButton;
    private JButton useSelectedButton;

    public ImageSetChooser(Frame owner, boolean modal) {
        super(owner, modal);
        this.initComponents();
        this.setLocationRelativeTo(null);
        ArrayList<String> activeImageSets = this.readConfigFile();
        ArrayList<ImageSetChooserPanel> data1 = new ArrayList<ImageSetChooserPanel>();
        ArrayList<ImageSetChooserPanel> data2 = new ArrayList<ImageSetChooserPanel>();
        ArrayList<Integer> si1 = new ArrayList<Integer>();
        ArrayList<Integer> si2 = new ArrayList<Integer>();
        FilenameFilter fileFilter = (dir, name) -> {
            if (name.equalsIgnoreCase("unused") || name.startsWith(".")) {
                return false;
            }
            if (com.group_finity.mascot.NeuroExtras.isFormSet(name) || !new File(dir + "/" + name + "/conf/actions.xml").exists() || !new File(dir + "/" + name + "/conf/behaviors.xml").exists()) {
                return false;
            }
            return new File(dir + "/" + name).isDirectory();
        };
        File dir2 = new File(topDir);
        String[] children = dir2.list(fileFilter);
        boolean onList1 = true;
        int row = 0;
        if (children != null) {
            for (String imageSet : children) {
                String imageFile = "./img/" + imageSet + "/shime1.png";
                String filePath = "./conf/";
                String actionsFile = filePath + "actions.xml";
                if (new File(filePath + "\u52d5\u4f5c.xml").exists()) {
                    actionsFile = filePath + "\u52d5\u4f5c.xml";
                }
                if (new File((filePath = "./conf/" + imageSet + "/") + "actions.xml").exists()) {
                    actionsFile = filePath + "actions.xml";
                }
                if (new File(filePath + "\u52d5\u4f5c.xml").exists()) {
                    actionsFile = filePath + "\u52d5\u4f5c.xml";
                }
                if (new File(filePath + "\u00d5\u00ef\u00f2\u00f5\u00a2\u00a3.xml").exists()) {
                    actionsFile = filePath + "\u00d5\u00ef\u00f2\u00f5\u00a2\u00a3.xml";
                }
                if (new File(filePath + "\u00a6-\u00ba@.xml").exists()) {
                    actionsFile = filePath + "\u00a6-\u00ba@.xml";
                }
                if (new File(filePath + "\u00f4\u00ab\u00ec\u00fd.xml").exists()) {
                    actionsFile = filePath + "\u00f4\u00ab\u00ec\u00fd.xml";
                }
                if (new File(filePath + "one.xml").exists()) {
                    actionsFile = filePath + "one.xml";
                }
                if (new File(filePath + "1.xml").exists()) {
                    actionsFile = filePath + "1.xml";
                }
                if (new File((filePath = "./img/" + imageSet + "/conf/") + "actions.xml").exists()) {
                    actionsFile = filePath + "actions.xml";
                }
                if (new File(filePath + "\u52d5\u4f5c.xml").exists()) {
                    actionsFile = filePath + "\u52d5\u4f5c.xml";
                }
                if (new File(filePath + "\u00d5\u00ef\u00f2\u00f5\u00a2\u00a3.xml").exists()) {
                    actionsFile = filePath + "\u00d5\u00ef\u00f2\u00f5\u00a2\u00a3.xml";
                }
                if (new File(filePath + "\u00a6-\u00ba@.xml").exists()) {
                    actionsFile = filePath + "\u00a6-\u00ba@.xml";
                }
                if (new File(filePath + "\u00f4\u00ab\u00ec\u00fd.xml").exists()) {
                    actionsFile = filePath + "\u00f4\u00ab\u00ec\u00fd.xml";
                }
                if (new File(filePath + "one.xml").exists()) {
                    actionsFile = filePath + "one.xml";
                }
                if (new File(filePath + "1.xml").exists()) {
                    actionsFile = filePath + "1.xml";
                }
                filePath = "./conf/";
                String behaviorsFile = filePath + "behaviors.xml";
                if (new File(filePath + "\u884c\u52d5.xml").exists()) {
                    behaviorsFile = filePath + "\u884c\u52d5.xml";
                }
                if (new File((filePath = "./conf/" + imageSet + "/") + "behaviors.xml").exists()) {
                    behaviorsFile = filePath + "behaviors.xml";
                }
                if (new File(filePath + "behavior.xml").exists()) {
                    behaviorsFile = filePath + "behavior.xml";
                }
                if (new File(filePath + "\u884c\u52d5.xml").exists()) {
                    behaviorsFile = filePath + "\u884c\u52d5.xml";
                }
                if (new File(filePath + "\u00de\u00ed\u00ee\u00d5\u00ef\u00f2.xml").exists()) {
                    behaviorsFile = filePath + "\u00de\u00ed\u00ee\u00d5\u00ef\u00f2.xml";
                }
                if (new File(filePath + "\u00aa\u00b5\u00a6-.xml").exists()) {
                    behaviorsFile = filePath + "\u00aa\u00b5\u00a6-.xml";
                }
                if (new File(filePath + "\u00ecs\u00f4\u00ab.xml").exists()) {
                    behaviorsFile = filePath + "\u00ecs\u00f4\u00ab.xml";
                }
                if (new File(filePath + "two.xml").exists()) {
                    behaviorsFile = filePath + "two.xml";
                }
                if (new File(filePath + "2.xml").exists()) {
                    behaviorsFile = filePath + "2.xml";
                }
                if (new File((filePath = "./img/" + imageSet + "/conf/") + "behaviors.xml").exists()) {
                    behaviorsFile = filePath + "behaviors.xml";
                }
                if (new File(filePath + "behavior.xml").exists()) {
                    behaviorsFile = filePath + "behavior.xml";
                }
                if (new File(filePath + "\u884c\u52d5.xml").exists()) {
                    behaviorsFile = filePath + "\u884c\u52d5.xml";
                }
                if (new File(filePath + "\u00de\u00ed\u00ee\u00d5\u00ef\u00f2.xml").exists()) {
                    behaviorsFile = filePath + "\u00de\u00ed\u00ee\u00d5\u00ef\u00f2.xml";
                }
                if (new File(filePath + "\u00aa\u00b5\u00a6-.xml").exists()) {
                    behaviorsFile = filePath + "\u00aa\u00b5\u00a6-.xml";
                }
                if (new File(filePath + "\u00ecs\u00f4\u00ab.xml").exists()) {
                    behaviorsFile = filePath + "\u00ecs\u00f4\u00ab.xml";
                }
                if (new File(filePath + "two.xml").exists()) {
                    behaviorsFile = filePath + "two.xml";
                }
                if (new File(filePath + "2.xml").exists()) {
                    behaviorsFile = filePath + "2.xml";
                }
                if (onList1) {
                    onList1 = false;
                    data1.add(new ImageSetChooserPanel(imageSet, actionsFile, behaviorsFile, imageFile));
                    if (activeImageSets.contains(imageSet) || this.selectAllSets) {
                        si1.add(row);
                    }
                } else {
                    onList1 = true;
                    data2.add(new ImageSetChooserPanel(imageSet, actionsFile, behaviorsFile, imageFile));
                    if (activeImageSets.contains(imageSet) || this.selectAllSets) {
                        si2.add(row);
                    }
                    ++row;
                }
                this.imageSets.add(imageSet);
            }
        }
        this.setUpList1();
        this.jList1.setListData((ImageSetChooserPanel[])data1.toArray(new ImageSetChooserPanel[0]));
        this.jList1.setSelectedIndices(this.convertIntegers(si1));
        this.setUpList2();
        this.jList2.setListData((ImageSetChooserPanel[])data2.toArray(new ImageSetChooserPanel[0]));
        this.jList2.setSelectedIndices(this.convertIntegers(si2));
    }

    public ArrayList<String> display() {
        this.setTitle(Main.getInstance().getLanguageBundle().getString("ShimejiImageSetChooser"));
        this.jLabel1.setText(Main.getInstance().getLanguageBundle().getString("SelectImageSetsToUse"));
        this.useSelectedButton.setText(Main.getInstance().getLanguageBundle().getString("UseSelected"));
        this.useAllButton.setText(Main.getInstance().getLanguageBundle().getString("UseAll"));
        this.cancelButton.setText(Main.getInstance().getLanguageBundle().getString("Cancel"));
        this.clearAllLabel.setText(Main.getInstance().getLanguageBundle().getString("ClearAll"));
        this.selectAllLabel.setText(Main.getInstance().getLanguageBundle().getString("SelectAll"));
        this.setVisible(true);
        if (this.closeProgram) {
            return null;
        }
        return this.imageSets;
    }

    private ArrayList<String> readConfigFile() {
        ArrayList<String> activeImageSets = new ArrayList<String>(Arrays.asList(Main.getInstance().getProperties().getProperty("ActiveShimeji", "").split("/")));
        this.selectAllSets = activeImageSets.get(0).trim().isEmpty();
        return activeImageSets;
    }

    private void updateConfigFile() {
        try (FileOutputStream output = new FileOutputStream(configFile);){
            Main.getInstance().getProperties().setProperty("ActiveShimeji", this.imageSets.toString().replace("[", "").replace("]", "").replace(", ", "/"));
            Main.getInstance().getProperties().store(output, "Shimeji-ee Configuration Options");
        }
        catch (Exception exception) {
            // empty catch block
        }
    }

    private void initComponents() {
        this.jScrollPane1 = new JScrollPane();
        this.jPanel2 = new JPanel();
        this.jList1 = new ShimejiList();
        this.jList2 = new ShimejiList();
        this.jLabel1 = new JLabel();
        this.jPanel1 = new JPanel();
        this.useSelectedButton = new JButton();
        this.useAllButton = new JButton();
        this.cancelButton = new JButton();
        this.jPanel4 = new JPanel();
        this.clearAllLabel = new JLabel();
        this.slashLabel = new JLabel();
        this.selectAllLabel = new JLabel();
        this.setDefaultCloseOperation(2);
        this.setTitle("Shimeji-ee Image Set Chooser");
        this.setMinimumSize(new Dimension(670, 495));
        this.jScrollPane1.setPreferredSize(new Dimension(518, 100));
        GroupLayout jPanel2Layout = new GroupLayout(this.jPanel2);
        this.jPanel2.setLayout(jPanel2Layout);
        jPanel2Layout.setHorizontalGroup(jPanel2Layout.createParallelGroup(GroupLayout.Alignment.LEADING).addGroup(jPanel2Layout.createSequentialGroup().addComponent(this.jList1, -1, 298, Short.MAX_VALUE).addGap(0, 0, 0).addComponent(this.jList2, -1, 300, Short.MAX_VALUE)));
        jPanel2Layout.setVerticalGroup(jPanel2Layout.createParallelGroup(GroupLayout.Alignment.LEADING).addComponent(this.jList2, -1, 376, Short.MAX_VALUE).addComponent(this.jList1, -1, 376, Short.MAX_VALUE));
        this.jScrollPane1.setViewportView(this.jPanel2);
        this.jLabel1.setText("Select Image Sets to Use:");
        this.jPanel1.setLayout(new FlowLayout(1, 10, 5));
        this.useSelectedButton.setText("Use Selected");
        this.useSelectedButton.setMaximumSize(new Dimension(130, 26));
        this.useSelectedButton.setPreferredSize(new Dimension(130, 26));
        this.useSelectedButton.addActionListener(this::useSelectedButtonActionPerformed);
        this.jPanel1.add(this.useSelectedButton);
        this.useAllButton.setText("Use All");
        this.useAllButton.setMaximumSize(new Dimension(95, 23));
        this.useAllButton.setMinimumSize(new Dimension(95, 23));
        this.useAllButton.setPreferredSize(new Dimension(130, 26));
        this.useAllButton.addActionListener(this::useAllButtonActionPerformed);
        this.jPanel1.add(this.useAllButton);
        this.cancelButton.setText("Cancel");
        this.cancelButton.setMaximumSize(new Dimension(95, 23));
        this.cancelButton.setMinimumSize(new Dimension(95, 23));
        this.cancelButton.setPreferredSize(new Dimension(130, 26));
        this.cancelButton.addActionListener(this::cancelButtonActionPerformed);
        this.jPanel1.add(this.cancelButton);
        this.jPanel4.setLayout(new BoxLayout(this.jPanel4, 2));
        this.clearAllLabel.setForeground(new Color(0, 0, 204));
        this.clearAllLabel.setText("Clear All");
        this.clearAllLabel.setCursor(new Cursor(12));
        this.clearAllLabel.addMouseListener(new MouseAdapter(){

            @Override
            public void mouseClicked(MouseEvent e) {
                ImageSetChooser.this.clearAllLabelMouseClicked(e);
            }
        });
        this.jPanel4.add(this.clearAllLabel);
        this.slashLabel.setText(" / ");
        this.jPanel4.add(this.slashLabel);
        this.selectAllLabel.setForeground(new Color(0, 0, 204));
        this.selectAllLabel.setText("Select All");
        this.selectAllLabel.setCursor(new Cursor(12));
        this.selectAllLabel.addMouseListener(new MouseAdapter(){

            @Override
            public void mouseClicked(MouseEvent e) {
                ImageSetChooser.this.selectAllLabelMouseClicked(e);
            }
        });
        this.jPanel4.add(this.selectAllLabel);
        GroupLayout layout = new GroupLayout(this.getContentPane());
        this.getContentPane().setLayout(layout);
        layout.setHorizontalGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING).addGroup(layout.createSequentialGroup().addContainerGap().addGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING).addComponent(this.jScrollPane1, GroupLayout.Alignment.TRAILING, -1, 600, Short.MAX_VALUE).addGroup(layout.createSequentialGroup().addComponent(this.jLabel1).addPreferredGap(LayoutStyle.ComponentPlacement.RELATED, 384, Short.MAX_VALUE).addComponent(this.jPanel4, -2, -1, -2)).addComponent(this.jPanel1, -1, 600, Short.MAX_VALUE)).addContainerGap()));
        layout.setVerticalGroup(layout.createParallelGroup(GroupLayout.Alignment.LEADING).addGroup(layout.createSequentialGroup().addContainerGap().addGroup(layout.createParallelGroup(GroupLayout.Alignment.TRAILING).addComponent(this.jLabel1).addComponent(this.jPanel4, -2, -1, -2)).addPreferredGap(LayoutStyle.ComponentPlacement.RELATED).addComponent(this.jScrollPane1, -1, 378, Short.MAX_VALUE).addPreferredGap(LayoutStyle.ComponentPlacement.UNRELATED).addComponent(this.jPanel1, -2, -1, -2).addGap(11, 11, 11)));
        this.pack();
    }

    private void clearAllLabelMouseClicked(MouseEvent evt) {
        this.jList1.clearSelection();
        this.jList2.clearSelection();
    }

    private void selectAllLabelMouseClicked(MouseEvent evt) {
        this.jList1.setSelectionInterval(0, this.jList1.getModel().getSize() - 1);
        this.jList2.setSelectionInterval(0, this.jList2.getModel().getSize() - 1);
    }

    private void useSelectedButtonActionPerformed(ActionEvent evt) {
        this.imageSets.clear();
        for (ImageSetChooserPanel obj : this.jList1.getSelectedValuesList()) {
            if (obj == null) continue;
            this.imageSets.add(obj.getImageSetName());
        }
        for (ImageSetChooserPanel obj : this.jList2.getSelectedValuesList()) {
            if (obj == null) continue;
            this.imageSets.add(obj.getImageSetName());
        }
        this.updateConfigFile();
        this.closeProgram = false;
        this.dispose();
    }

    private void useAllButtonActionPerformed(ActionEvent evt) {
        this.updateConfigFile();
        this.closeProgram = false;
        this.dispose();
    }

    private void cancelButtonActionPerformed(ActionEvent evt) {
        this.dispose();
    }

    private int[] convertIntegers(List<Integer> integers) {
        return integers.stream().mapToInt(Integer::intValue).toArray();
    }

    private void setUpList1() {
        this.jList1.setSelectionModel(new DefaultListSelectionModel(){

            @Override
            public void setSelectionInterval(int index0, int index1) {
                if (this.isSelectedIndex(index0)) {
                    this.removeSelectionInterval(index0, index1);
                } else {
                    this.addSelectionInterval(index0, index1);
                }
            }
        });
    }

    private void setUpList2() {
        this.jList2.setSelectionModel(new DefaultListSelectionModel(){

            @Override
            public void setSelectionInterval(int index0, int index1) {
                if (this.isSelectedIndex(index0)) {
                    this.removeSelectionInterval(index0, index1);
                } else {
                    this.addSelectionInterval(index0, index1);
                }
            }
        });
    }

    public static void main(String[] args) {
        EventQueue.invokeLater(() -> {
            new ImageSetChooser((Frame)new JFrame(), true).display();
            System.exit(0);
        });
    }
}

