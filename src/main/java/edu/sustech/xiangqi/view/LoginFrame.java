package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.account.AccountService;
import edu.sustech.xiangqi.account.AccountService.Session;

import javax.swing.JFrame;
import java.util.function.Consumer;

public class LoginFrame extends JFrame {
    private final LoginPanel loginPanel;
    public LoginFrame(AccountService accounts, Consumer<Session> callback) {
        super("中国象棋");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        loginPanel = new LoginPanel(accounts, session -> {
            dispose();
            callback.accept(session);
        });

        setContentPane(loginPanel);
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    public LoginPanel getLoginPanel(){
        return loginPanel;
    }

}
