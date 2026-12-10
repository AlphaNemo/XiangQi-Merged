package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.account.AccountService;
import edu.sustech.xiangqi.account.AccountService.Session;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.Consumer;

public class LoginPanel extends JPanel {
    public LoginPanel(AccountService accounts, Consumer<Session> callback) {
        super(new GridBagLayout());
        setBackground(ViewStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(32, 40, 32, 40));

        JPanel card = new JPanel(new BorderLayout(0, 20));
        card.setBackground(ViewStyle.SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ViewStyle.BORDER),
                BorderFactory.createEmptyBorder(24, 28, 20, 28)));
        add(card);

        JLabel heading = new JLabel("账号登录", JLabel.CENTER);
        heading.setForeground(ViewStyle.TEXT);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 24f));
        card.add(heading, BorderLayout.NORTH);

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JTextField username = new JTextField(24);
        styleField(username);
        JLabel usernameLabel = new JLabel("用户名");
        styleLabel(usernameLabel);
        usernameLabel.setLabelFor(username);
        form.add(usernameLabel);
        form.add(Box.createVerticalStrut(4));
        form.add(username);
        form.add(Box.createVerticalStrut(12));

        JPasswordField password = new JPasswordField(24);
        styleField(password);
        JLabel passwordLabel = new JLabel("密码");
        styleLabel(passwordLabel);
        passwordLabel.setLabelFor(password);
        form.add(passwordLabel);
        form.add(Box.createVerticalStrut(4));
        form.add(password);

        JButton submitButton = new JButton("登录");
        submitButton.setBackground(ViewStyle.ACCENT);
        submitButton.setForeground(ViewStyle.SURFACE);
        submitButton.setOpaque(true);
        submitButton.setFont(submitButton.getFont().deriveFont(Font.BOLD, 14f));
        submitButton.setMargin(new Insets(8, 14, 8, 14));
        JPanel submitRow = new JPanel(new BorderLayout());
        submitRow.add(submitButton);
        form.add(Box.createVerticalStrut(16));
        form.add(submitRow);
        for (java.awt.Component component : form.getComponents()) {
            ((JComponent) component).setAlignmentX(LEFT_ALIGNMENT);
        }
        card.add(form, BorderLayout.CENTER);

        JButton switchButton = new JButton("注册账号");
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

        JButton guestButton = new JButton("游客登录");
        guestButton.addActionListener(e -> callback.accept(accounts.guest()));
        JPanel links = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        links.setOpaque(false);
        for (JButton button : new JButton[]{switchButton, guestButton}) {
            button.setContentAreaFilled(false);
            button.setForeground(ViewStyle.ACCENT);
            links.add(button);
        }
        card.add(links, BorderLayout.SOUTH);
    }

    private static void styleField(JTextField field) {
        field.setFont(field.getFont().deriveFont(14f));
        field.setForeground(ViewStyle.TEXT);
        field.setBackground(ViewStyle.SURFACE);
        field.setMargin(new Insets(6, 9, 6, 9));
    }

    private static void styleLabel(JLabel label) {
        label.setForeground(ViewStyle.TEXT);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
    }
}
