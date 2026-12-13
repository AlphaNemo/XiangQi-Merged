package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.account.AccountService;
import edu.sustech.xiangqi.account.AccountService.Session;
import edu.sustech.xiangqi.view.UiComponents.FlatButton;
import edu.sustech.xiangqi.view.UiComponents.FlatButton.Variant;
import edu.sustech.xiangqi.view.UiComponents.RoundedPanel;
import edu.sustech.xiangqi.view.UiComponents.StyledPasswordField;
import edu.sustech.xiangqi.view.UiComponents.StyledTextField;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.Consumer;

/**
 * 提供账号登录、账号注册和游客登录入口的 Swing 面板。
 * 登录和注册共用同一组输入框，账号操作由 {@link AccountService} 执行。
 * 账号登录或游客登录成功后，通过回调将会话交给上层窗口。
 */
public class LoginPanel extends JPanel {
    private final FlatButton submitButton;

    /**
     * 搭建登录界面并绑定模式切换、表单提交和游客登录事件。
     *
     * @param accounts 处理账号注册、登录及游客会话创建的服务
     * @param callback 登录成功后接收会话的回调
     */
    public LoginPanel(AccountService accounts, Consumer<Session> callback) {
        super(new GridBagLayout());
        setBackground(ViewStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(36, 44, 36, 44));

        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 20), 14, true);
        card.setBorder(BorderFactory.createEmptyBorder(28, 32, 24, 32));
        add(card);

        // 顶部品牌区：朱砂红印章徽标 + 标题 + 副标题
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));

        JPanel sealRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        sealRow.setOpaque(false);
        sealRow.add(new SealBadge());

        JLabel heading = new JLabel("账号登录", JLabel.CENTER);
        heading.setForeground(ViewStyle.TEXT);
        heading.setFont(ViewStyle.uiFont(Font.BOLD, 22f));
        heading.setAlignmentX(CENTER_ALIGNMENT);

        JLabel subtitle = new JLabel("现代水墨风象棋对战", JLabel.CENTER);
        subtitle.setForeground(ViewStyle.MUTED_TEXT);
        subtitle.setFont(ViewStyle.uiFont(Font.PLAIN, 12f));
        subtitle.setAlignmentX(CENTER_ALIGNMENT);

        sealRow.setAlignmentX(CENTER_ALIGNMENT);
        header.add(sealRow);
        header.add(Box.createVerticalStrut(10));
        header.add(heading);
        header.add(Box.createVerticalStrut(4));
        header.add(subtitle);
        card.add(header, BorderLayout.NORTH);

        // 表单区
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        StyledTextField username = new StyledTextField(22);
        JLabel usernameLabel = new JLabel("用户名");
        styleLabel(usernameLabel);
        usernameLabel.setLabelFor(username);
        form.add(usernameLabel);
        form.add(Box.createVerticalStrut(6));
        form.add(username);
        form.add(Box.createVerticalStrut(14));

        StyledPasswordField password = new StyledPasswordField(22);
        JLabel passwordLabel = new JLabel("密码");
        styleLabel(passwordLabel);
        passwordLabel.setLabelFor(password);
        form.add(passwordLabel);
        form.add(Box.createVerticalStrut(6));
        form.add(password);

        submitButton = new FlatButton("登录", Variant.PRIMARY);
        submitButton.setFont(ViewStyle.uiFont(Font.BOLD, 14f));
        submitButton.setMargin(new Insets(10, 16, 10, 16));
        JPanel submitRow = new JPanel(new BorderLayout());
        submitRow.setOpaque(false);
        submitRow.add(submitButton);
        form.add(Box.createVerticalStrut(20));
        form.add(submitRow);

        for (java.awt.Component component : form.getComponents()) {
            ((JComponent) component).setAlignmentX(LEFT_ALIGNMENT);
        }
        card.add(form, BorderLayout.CENTER);

        FlatButton switchButton = new FlatButton("注册账号", Variant.GHOST, 6);
        switchButton.setFont(ViewStyle.uiFont(Font.PLAIN, 13f));
        switchButton.setMargin(new Insets(4, 8, 4, 8));

        switchButton.addActionListener(e -> {
            boolean registering = "登录".equals(submitButton.getText());
            heading.setText(registering ? "注册账号" : "账号登录");
            submitButton.setText(registering ? "注册" : "登录");
            switchButton.setText(registering ? "返回登录" : "注册账号");
            password.setText("");
            username.requestFocusInWindow();
        });

        submitButton.addActionListener(e -> {
            String name = username.getText().strip();
            char[] secret = password.getPassword();
            try {
                if ("注册".equals(submitButton.getText())) {
                    accounts.register(name, secret);
                    switchButton.doClick(0);
                    JOptionPane.showMessageDialog(this, "注册成功，请登录。");
                } else {
                    callback.accept(accounts.login(name, secret));
                }
            } catch (IOException | IllegalArgumentException error) {
                JOptionPane.showMessageDialog(this, error.getMessage(), "账号",
                        JOptionPane.ERROR_MESSAGE);
            } finally {
                Arrays.fill(secret, '\0');
                password.setText("");
            }
        });

        FlatButton guestButton = new FlatButton("游客登录", Variant.GHOST, 6);
        guestButton.setFont(ViewStyle.uiFont(Font.PLAIN, 13f));
        guestButton.setMargin(new Insets(4, 8, 4, 8));
        guestButton.addActionListener(e -> callback.accept(accounts.guest()));

        JLabel dot = new JLabel("·");
        dot.setForeground(ViewStyle.BORDER);
        dot.setFont(ViewStyle.uiFont(Font.BOLD, 14f));

        JPanel links = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        links.setOpaque(false);
        links.add(switchButton);
        links.add(dot);
        links.add(guestButton);
        card.add(links, BorderLayout.SOUTH);
    }

    JButton getSubmitButton() {
        return submitButton;
    }

    /** 将字段标签设为统一的文字颜色和粗体字号。 */
    private static void styleLabel(JLabel label) {
        label.setForeground(ViewStyle.TEXT);
        label.setFont(ViewStyle.uiFont(Font.BOLD, 13f));
    }

    /** 朱砂红方形书法印章徽标。 */
    private static final class SealBadge extends JComponent {
        SealBadge() {
            setPreferredSize(new Dimension(44, 44));
            setMinimumSize(new Dimension(44, 44));
            setMaximumSize(new Dimension(44, 44));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            int w = getWidth();
            int h = getHeight();

            // 朱砂红微渐变印体
            g.setPaint(new GradientPaint(0, 0, new Color(0xC2, 0x3F, 0x3F), 0, h, new Color(0xA6, 0x2F, 0x2F)));
            g.fill(new RoundRectangle2D.Float(0, 0, w, h, 6f, 6f));

            // 内侧宣纸白细框
            g.setColor(new Color(255, 252, 245, 185));
            g.setStroke(new BasicStroke(1.2f));
            g.draw(new RoundRectangle2D.Float(3f, 3f, w - 6f, h - 6f, 4f, 4f));

            // 传统竖排书法字："象" 上、"棋" 下
            g.setColor(new Color(0xFF, 0xFD, 0xF8));
            g.setFont(ViewStyle.calligraphyFont(Font.BOLD, 17f));
            var fm = g.getFontMetrics();
            int baselineOffset = (fm.getAscent() - fm.getDescent()) / 2;

            String topChar = "象";
            String bottomChar = "棋";
            int xTop = (w - fm.stringWidth(topChar)) / 2;
            int xBottom = (w - fm.stringWidth(bottomChar)) / 2;
            int yTop = Math.round(h / 2f - 9f) + baselineOffset;
            int yBottom = Math.round(h / 2f + 9f) + baselineOffset;

            g.drawString(topChar, xTop, yTop);
            g.drawString(bottomChar, xBottom, yBottom);
            g.dispose();
        }
    }
}
