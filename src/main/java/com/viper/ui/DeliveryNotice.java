package com.viper.ui;

import javax.swing.*;
import java.awt.*;

final class DeliveryNotice {
    private JWindow window;
    private final Timer timeout = new Timer(1400, event -> dispose());

    DeliveryNotice() { timeout.setRepeats(false); }

    void show(Window owner) {
        if (owner == null || !owner.isShowing()) return;
        if (window == null || owner != window.getOwner()) {
            dispose();
            window = new JWindow(owner);
            window.setFocusableWindowState(false);
            window.setAutoRequestFocus(false);
            JLabel label = new JLabel("Sent to Viper");
            label.setOpaque(true);
            label.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 4, 0, 0, new Color(0xff8200)),
                    BorderFactory.createEmptyBorder(8, 12, 8, 12)));
            window.add(label);
            window.pack();
        }
        Point location = owner.getLocationOnScreen();
        window.setLocation(location.x + owner.getWidth() - window.getWidth() - 18,
                location.y + owner.getInsets().top + 18);
        window.setVisible(true);
        timeout.restart();
    }

    void dispose() {
        timeout.stop();
        if (window != null) window.dispose();
        window = null;
    }
}
