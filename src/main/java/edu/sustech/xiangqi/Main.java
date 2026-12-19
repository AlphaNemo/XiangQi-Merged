package edu.sustech.xiangqi;

import edu.sustech.xiangqi.account.AccountService;
import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.persistence.SaveRepository;
import edu.sustech.xiangqi.persistence.StatsRepository;
import edu.sustech.xiangqi.view.ChessFrame;
import edu.sustech.xiangqi.view.LoginFrame;

import javax.swing.SwingUtilities;
import java.nio.file.Path;

// 程序入口
public class Main {
    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        SwingUtilities.invokeLater(() -> {
            Path directory = Path.of(System.getProperty("user.home"), ".xiangqi");
            AccountService accounts = new AccountService(directory);
            SaveRepository saves = new SaveRepository(directory.resolve("saves"));
            StatsRepository stats = new StatsRepository(directory.resolve("stats"));
            showLogin(accounts, saves, stats);
        });
    }

    private static void showLogin(AccountService accounts, SaveRepository saves, StatsRepository stats) {
        LoginFrame loginFrame = new LoginFrame(accounts,
                session -> new ChessFrame(new Board(), session, saves, stats,
                        () -> showLogin(accounts, saves, stats)).setVisible(true));
        loginFrame.setVisible(true);
    }
}
