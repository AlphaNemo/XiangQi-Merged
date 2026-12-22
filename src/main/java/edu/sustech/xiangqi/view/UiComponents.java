package edu.sustech.xiangqi.view;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

/**
 * 现代极简水墨风轻量级 Swing 自定义控件集合。
 */
final class UiComponents {
    private UiComponents() {
    }

    /** 圆角卡片面板，支持细边框与极淡投影。 */
    static class RoundedPanel extends JPanel {
        private final int arc;
        private final Color bg;
        private final Color borderColor;
        private final boolean followTheme;
        private final boolean drawShadow;

        RoundedPanel(LayoutManager layout, int arc, boolean drawShadow) {
            super(layout);
            this.arc = arc;
            this.bg = null;
            this.borderColor = null;
            this.followTheme = true;
            this.drawShadow = drawShadow;
            setOpaque(false);
        }

        RoundedPanel(LayoutManager layout, int arc, Color bg, Color borderColor, boolean drawShadow) {
            super(layout);
            this.arc = arc;
            this.bg = bg;
            this.borderColor = borderColor;
            this.followTheme = false;
            this.drawShadow = drawShadow;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int shadowPad = drawShadow ? 3 : 0;
            int w = getWidth() - shadowPad * 2;
            int h = getHeight() - shadowPad * 2;
            if (drawShadow) {
                g.setColor(new Color(30, 38, 36, 14));
                g.fillRoundRect(shadowPad, shadowPad + 2, w, h, arc, arc);
                g.setColor(new Color(30, 38, 36, 8));
                g.fillRoundRect(shadowPad - 1, shadowPad + 3, w + 2, h + 1, arc + 2, arc + 2);
            }
            Color fill = followTheme ? ViewStyle.SURFACE : bg;
            Color stroke = followTheme ? ViewStyle.BORDER : borderColor;
            g.setColor(fill);
            g.fillRoundRect(shadowPad, shadowPad, w - 1, h - 1, arc, arc);
            if (stroke != null) {
                g.setColor(stroke);
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(shadowPad, shadowPad, w - 1, h - 1, arc, arc);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** 扁平圆角按钮，支持 Primary / Secondary / Danger / Ghost 四种视觉变体。 */
    static class FlatButton extends JButton {
        enum Variant {
            PRIMARY, SECONDARY, DANGER, GHOST
        }

        private Variant variant;
        private final int arc;

        FlatButton(String text, Variant variant) {
            this(text, variant, 8);
        }

        FlatButton(String text, Variant variant, int arc) {
            super(text);
            this.variant = variant;
            this.arc = arc;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(ViewStyle.uiFont(Font.BOLD, 13f));
            setMargin(new Insets(7, 14, 7, 14));
        }

        void setVariant(Variant variant) {
            this.variant = variant;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            boolean enabled = isEnabled();
            boolean hover = enabled && getModel().isRollover();
            boolean pressed = enabled && getModel().isPressed();

            Color fill = null;
            Color stroke = null;
            Color textColor;

            switch (variant) {
                case PRIMARY -> {
                    fill = !enabled ? new Color(0xA6, 0xB8, 0xBA)
                            : (pressed ? ViewStyle.ACCENT_HOVER
                            : (hover ? ViewStyle.ACCENT_HOVER : ViewStyle.ACCENT));
                    textColor = Color.WHITE;
                }
                case SECONDARY -> {
                    fill = !enabled ? ViewStyle.BACKGROUND
                            : (pressed ? ViewStyle.BORDER
                            : (hover ? ViewStyle.SURFACE_MUTED : ViewStyle.SURFACE));
                    stroke = ViewStyle.BORDER;
                    textColor = enabled ? ViewStyle.TEXT : ViewStyle.MUTED_TEXT;
                }
                case DANGER -> {
                    fill = !enabled ? ViewStyle.BACKGROUND
                            : (pressed ? new Color(0xF3, 0xDA, 0xDA)
                            : (hover ? ViewStyle.RED_SOFT : ViewStyle.SURFACE));
                    stroke = enabled ? ViewStyle.RED_PIECE : ViewStyle.BORDER;
                    textColor = enabled ? ViewStyle.RED_PIECE : ViewStyle.MUTED_TEXT;
                }
                case GHOST -> {
                    if (hover || pressed) {
                        fill = ViewStyle.SURFACE_MUTED;
                    }
                    textColor = enabled ? ViewStyle.ACCENT : ViewStyle.MUTED_TEXT;
                }
                default -> textColor = ViewStyle.TEXT;
            }

            if (fill != null) {
                g.setColor(fill);
                g.fillRoundRect(0, 0, w - 1, h - 1, arc, arc);
            }
            if (stroke != null) {
                g.setColor(stroke);
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            }
            setForeground(textColor);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** 圆角文本输入框，获焦时边框高亮为黛青色。 */
    static class StyledTextField extends JTextField {
        StyledTextField(int columns) {
            super(columns);
            setOpaque(false);
            setFont(ViewStyle.uiFont(Font.PLAIN, 14f));
            setForeground(ViewStyle.TEXT);
            setCaretColor(ViewStyle.ACCENT);
            setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    repaint();
                }

                @Override
                public void focusLost(FocusEvent e) {
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(ViewStyle.SURFACE);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g.setColor(isFocusOwner() ? ViewStyle.ACCENT : ViewStyle.BORDER);
            g.setStroke(new BasicStroke(isFocusOwner() ? 1.5f : 1f));
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** 圆角密码输入框，获焦时边框高亮为黛青色。 */
    static class StyledPasswordField extends JPasswordField {
        StyledPasswordField(int columns) {
            super(columns);
            setOpaque(false);
            setFont(ViewStyle.uiFont(Font.PLAIN, 14f));
            setForeground(ViewStyle.TEXT);
            setCaretColor(ViewStyle.ACCENT);
            setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    repaint();
                }

                @Override
                public void focusLost(FocusEvent e) {
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(ViewStyle.SURFACE);
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g.setColor(isFocusOwner() ? ViewStyle.ACCENT : ViewStyle.BORDER);
            g.setStroke(new BasicStroke(isFocusOwner() ? 1.5f : 1f));
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** 胶囊形模式/状态徽章。 */
    static class StatusBadge extends JLabel {
        private Color pillBg = ViewStyle.ACCENT_SOFT;

        StatusBadge(String text) {
            super(text);
            setOpaque(false);
            setFont(ViewStyle.uiFont(Font.BOLD, 12f));
            setForeground(ViewStyle.ACCENT);
            setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
        }

        void setBadgeStyle(Color bg, Color fg) {
            this.pillBg = bg;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(pillBg);
            int arc = getHeight();
            g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    /** 统一风格的信息提示框（单确定按钮）。 */
    static void showMessage(java.awt.Component parent, String title, String message) {
        showDialog(parent, title, createMessageBody(message), "确定", null, FlatButton.Variant.PRIMARY);
    }

    /** 统一风格的错误提示框（红色标题与危险按钮样式）。 */
    static void showError(java.awt.Component parent, String title, String message) {
        showDialog(parent, title, createMessageBody(message), "确定", null, FlatButton.Variant.DANGER);
    }

    /** 统一风格的二选一确认框，点击确定返回 true。 */
    static boolean showConfirm(java.awt.Component parent, String title, String message) {
        return showDialog(parent, title, createMessageBody(message), "确定", "取消", FlatButton.Variant.PRIMARY);
    }

    static boolean showCustomConfirm(java.awt.Component parent, String title, javax.swing.JComponent content,
                                     String okText, String cancelText) {
        return showDialog(parent, title, content, okText, cancelText, FlatButton.Variant.PRIMARY);
    }

    private static javax.swing.JComponent createMessageBody(String message) {
        javax.swing.JTextArea area = new javax.swing.JTextArea(message);
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setFont(ViewStyle.uiFont(Font.PLAIN, 14f));
        area.setForeground(ViewStyle.TEXT);
        area.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        area.setColumns(26);
        return area;
    }

    private static boolean showDialog(java.awt.Component parent, String title, javax.swing.JComponent body,
                                      String okText, String cancelText, FlatButton.Variant okVariant) {
        java.awt.Window owner = parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent);
        if (owner == null && parent instanceof java.awt.Window w) {
            owner = w;
        }
        javax.swing.JDialog dialog = new javax.swing.JDialog(owner, title, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        dialog.setBackground(new Color(0, 0, 0, 0));

        final boolean[] confirmed = {false};

        RoundedPanel card = new RoundedPanel(new java.awt.BorderLayout(0, 14), 14, true);
        card.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        JLabel titleLabel = new JLabel(title == null || title.isBlank() ? "提示" : title);
        titleLabel.setFont(ViewStyle.uiFont(Font.BOLD, 16f));
        titleLabel.setForeground(okVariant == FlatButton.Variant.DANGER ? ViewStyle.RED_PIECE : ViewStyle.TEXT);
        titleLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, ViewStyle.BORDER),
                BorderFactory.createEmptyBorder(0, 0, 10, 0)));

        final java.awt.Point[] dragOffset = {null};
        titleLabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                dragOffset[0] = e.getPoint();
            }
        });
        titleLabel.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override
            public void mouseDragged(java.awt.event.MouseEvent e) {
                if (dragOffset[0] != null) {
                    java.awt.Point loc = dialog.getLocation();
                    dialog.setLocation(loc.x + e.getX() - dragOffset[0].x, loc.y + e.getY() - dragOffset[0].y);
                }
            }
        });

        JPanel btnRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
        btnRow.setOpaque(false);
        if (cancelText != null) {
            FlatButton cancelBtn = new FlatButton(cancelText, FlatButton.Variant.SECONDARY);
            cancelBtn.addActionListener(e -> {
                confirmed[0] = false;
                dialog.dispose();
            });
            btnRow.add(cancelBtn);
        }
        FlatButton okBtn = new FlatButton(okText, okVariant);
        okBtn.addActionListener(e -> {
            confirmed[0] = true;
            dialog.dispose();
        });
        btnRow.add(okBtn);

        card.add(titleLabel, java.awt.BorderLayout.NORTH);
        card.add(body, java.awt.BorderLayout.CENTER);
        card.add(btnRow, java.awt.BorderLayout.SOUTH);

        JPanel wrapper = new JPanel(new java.awt.BorderLayout());
        wrapper.setOpaque(false);
        wrapper.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        wrapper.add(card, java.awt.BorderLayout.CENTER);

        dialog.setContentPane(wrapper);
        dialog.getRootPane().setDefaultButton(okBtn);
        dialog.getRootPane().registerKeyboardAction(
                e -> dialog.dispose(),
                javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
                javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
        return confirmed[0];
    }
}
