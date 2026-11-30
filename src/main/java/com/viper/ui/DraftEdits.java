package com.viper.ui;

import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Container;

/** Watch the extension-owned form controls, including fields on inactive payload cards. */
final class DraftEdits {
    static void watch(Component component, Runnable changed) {
        if (component instanceof JTextComponent text) {
            text.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent e) { changed.run(); }
                public void removeUpdate(DocumentEvent e) { changed.run(); }
                public void changedUpdate(DocumentEvent e) { changed.run(); }
            });
        } else if (component instanceof JComboBox<?> combo) {
            combo.addItemListener(e -> changed.run());
        } else if (component instanceof JCheckBox check) {
            check.addItemListener(e -> changed.run());
        } else if (component instanceof JList<?> list) {
            list.getModel().addListDataListener(new ListDataListener() {
                public void intervalAdded(ListDataEvent e) { changed.run(); }
                public void intervalRemoved(ListDataEvent e) { changed.run(); }
                public void contentsChanged(ListDataEvent e) { changed.run(); }
            });
        } else if (component instanceof Container container) {
            if (container instanceof JSpinner spinner) spinner.addChangeListener(e -> changed.run());
            for (Component child : container.getComponents()) watch(child, changed);
        }
    }
}
