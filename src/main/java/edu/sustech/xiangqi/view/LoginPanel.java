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

/**
 * 提供账号登录、账号注册和游客登录入口的 Swing 面板。
 * 登录和注册共用同一组输入框，账号操作由 {@link AccountService} 执行。
 * 账号登录或游客登录成功后，通过回调将会话交给上层窗口。
 */
public class LoginPanel extends JPanel {
    /**
     * 搭建登录界面并绑定模式切换、表单提交和游客登录事件。
     *
     * @param accounts 处理账号注册、登录及游客会话创建的服务
     * @param callback 登录成功后接收会话的回调
     */
    public LoginPanel(AccountService accounts, Consumer<Session> callback) {
        // 使用默认的 GridBagLayout 约束，将唯一的卡片放在面板中央。
        super(new GridBagLayout());
        setBackground(ViewStyle.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(32, 40, 32, 40));

        // 卡片从上到下放置标题、表单和底部入口，复合边框同时提供描边和内边距。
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

        // 表单沿纵向排列标签、输入框和提交按钮，透明背景露出卡片底色。
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JTextField username = new JTextField(24);
        styleField(username);
        JLabel usernameLabel = new JLabel("用户名");
        styleLabel(usernameLabel);
        // 为两个标签关联对应的输入框，让辅助技术能够识别输入框的用途。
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
        // 提交按钮占据这一行的中央区域，随容器宽度伸展。
        JPanel submitRow = new JPanel(new BorderLayout());
        submitRow.add(submitButton);
        form.add(Box.createVerticalStrut(16));
        form.add(submitRow);
        // BoxLayout 根据子组件的横向对齐属性排版，统一设置为左对齐。
        for (java.awt.Component component : form.getComponents()) {
            ((JComponent) component).setAlignmentX(LEFT_ALIGNMENT);
        }
        card.add(form, BorderLayout.CENTER);

        JButton switchButton = new JButton("注册账号");
        switchButton.addActionListener(e -> {
            // 当前提交按钮的文字表示当前模式，据此切换标题和两个按钮的文字。
            boolean registering = "登录".equals(submitButton.getText());
            heading.setText(registering ? "注册账号" : "账号登录");
            submitButton.setText(registering ? "注册" : "登录");
            switchButton.setText(registering ? "返回登录" : "注册账号");
            // 模式切换时保留用户名，清空密码，并尝试将焦点移回用户名输入框。
            password.setText("");
            username.requestFocusInWindow();
        });
        submitButton.addActionListener(e -> {
            // 去除用户名首尾空白，密码保留原样并以可清零的字符数组传给账号服务。
            String name = username.getText().strip();
            char[] secret = password.getPassword();
            try {
                if ("注册".equals(submitButton.getText())) {
                    accounts.register(name, secret);
                    // 注册成功后复用切换按钮的处理逻辑返回登录页，随后提示用户登录。
                    switchButton.doClick(0);
                    JOptionPane.showMessageDialog(this, "注册成功，请登录。");
                } else {
                    callback.accept(accounts.login(name, secret));
                }
            } catch (IOException | IllegalArgumentException error) {
                // 将账号操作中的输入错误或 I/O 错误显示在当前窗口。
                JOptionPane.showMessageDialog(this, error.getMessage(), "账号",
                        JOptionPane.ERROR_MESSAGE);
            } finally {
                // 无论提交结果如何，都清零本次读取的字符数组并清空密码框。
                Arrays.fill(secret, '\0');
                password.setText("");
            }
        });

        // 游客入口直接创建游客会话，无需读取表单中的用户名和密码。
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

    /** 为用户名框和密码框应用统一的字体、配色及输入区域内边距。 */
    private static void styleField(JTextField field) {
        field.setFont(field.getFont().deriveFont(14f));
        field.setForeground(ViewStyle.TEXT);
        field.setBackground(ViewStyle.SURFACE);
        field.setMargin(new Insets(6, 9, 6, 9));
    }

    /** 将字段标签设为统一的文字颜色和粗体字号。 */
    private static void styleLabel(JLabel label) {
        label.setForeground(ViewStyle.TEXT);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
    }
}
