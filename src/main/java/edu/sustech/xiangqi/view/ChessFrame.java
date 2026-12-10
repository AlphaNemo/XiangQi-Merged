package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.account.AccountService.Session;
import edu.sustech.xiangqi.controller.ChessController;
import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.model.ChessManual;
import edu.sustech.xiangqi.persistence.SaveRepository;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ChessFrame extends JFrame {
    private static final long serialVersionUID = 1L;

    private final BoardPanel boardPanel;
    private final Board board;
    private final ChessController controller;
    private final JLabel status = new JLabel();
    private final JLabel lastMove = new JLabel();
    private final JButton resign = new JButton("认输");
    private final JButton draw = new JButton("提和");

    public ChessFrame(Board board, Session session, SaveRepository saves) {
        super(session.isGuest() ? "中国象棋 · 游客" : "中国象棋 · " + session.getUsername());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        this.board = board;
        boardPanel = new BoardPanel(board);
        controller = new ChessController(board, boardPanel, this::refreshStatus);
        boardPanel.addMouseListener(controller);

        JMenu game = new JMenu("存档");
        JMenuItem save = new JMenuItem("保存当前棋局");
        save.setEnabled(!session.isGuest());
        save.addActionListener(event -> {
            try {
                saves.save(session, board);
                JOptionPane.showMessageDialog(this, "棋局已保存。");
            } catch (IOException e) {
                showError(e);
            }
        });
        JMenuItem load = new JMenuItem("读取存档");
        load.setEnabled(!session.isGuest());
        load.addActionListener(event -> {
            try {
                saves.load(session, board);
                controller.refreshGame();
            } catch (IOException e) {
                showError(e);
            }
        });
        game.add(save);
        game.add(load);
        JMenuBar menu = new JMenuBar();
        menu.add(game);
        setJMenuBar(menu);

        JButton restart = new JButton("重开一局");
        restart.addActionListener(event -> {
            board.reset();
            controller.refreshGame();
        });
        resign.addActionListener(event -> {
            boolean red = board.isRedTurn();
            if (confirm(side(red) + "确认认输？")) {
                board.resign(red);
                controller.refreshGame();
            }
        });
        draw.addActionListener(event -> {
            boolean red = board.isRedTurn();
            if (confirm(side(red) + "提和，" + side(!red) + "是否同意？")) {
                board.requestDraw(red);
                board.requestDraw(!red);
                controller.refreshGame();
            }
        });
        JButton importButton = new JButton("导入棋谱");
        importButton.addActionListener(event -> importManual());
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        controls.setOpaque(false);
        controls.add(restart);
        controls.add(importButton);
        controls.add(resign);
        controls.add(draw);
        JPanel information = new JPanel(new BorderLayout(0, 6));
        information.setBackground(ViewStyle.SURFACE);
        information.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ViewStyle.BORDER),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)));
        status.setFont(status.getFont().deriveFont(Font.BOLD, 16f));
        status.setForeground(ViewStyle.TEXT);
        lastMove.setForeground(ViewStyle.MUTED_TEXT);
        information.add(status, BorderLayout.NORTH);
        information.add(lastMove, BorderLayout.SOUTH);
        JPanel boardArea = new JPanel(new GridBagLayout());
        boardArea.setOpaque(false);
        boardArea.add(boardPanel);

        JPanel content = new JPanel(new BorderLayout(0, 14));
        content.setBackground(ViewStyle.BACKGROUND);
        content.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        content.add(information, BorderLayout.NORTH);
        content.add(boardArea, BorderLayout.CENTER);
        content.add(controls, BorderLayout.SOUTH);
        setContentPane(content);
        refreshStatus();
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    private void refreshStatus() {
        boolean red = board.isRedTurn();
        status.setText(switch (board.getResult()) {
            case ONGOING -> side(red) + "走棋" + (board.isInCheck(red) ? " · 被将军" : "");
            case RED_WIN -> "红方胜 · " + board.getResultReason();
            case BLACK_WIN -> "黑方胜 · " + board.getResultReason();
            case DRAW -> "和棋 · " + board.getResultReason();
        });
        var move = board.getLastMove();
        lastMove.setText(move == null ? "上一步：—" : "上一步：" + move.getMovedPieceName() + " " + move);
        resign.setEnabled(!board.isGameOver());
        draw.setEnabled(!board.isGameOver());
    }

    private static String side(boolean red) {
        return red ? "红方" : "黑方";
    }

    private boolean confirm(String message) {
        return JOptionPane.showConfirmDialog(this, message, "确认", JOptionPane.YES_NO_OPTION)
                == JOptionPane.YES_OPTION;
    }

    // 棋谱导入：选择文本文件，逐步重放校验成功后一次性替换当前局面
    private void importManual() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            Path path = chooser.getSelectedFile().toPath();
            byte[] bytes = Files.readAllBytes(path);
            String text = new String(bytes, StandardCharsets.UTF_8);
            // 兼容 Windows 记事本另存的 GBK/ANSI 文本
            if (text.indexOf('\uFFFD') >= 0) {
                text = new String(bytes, Charset.forName("GBK"));
            }
            ChessManual.ImportResult result = ChessManual.importTo(board, text);
            controller.refreshGame();
            JOptionPane.showMessageDialog(this, result.getMessage(),
                    result.isSuccess() ? "导入成功" : "导入失败",
                    result.isSuccess() ? JOptionPane.INFORMATION_MESSAGE
                            : JOptionPane.ERROR_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "读取棋谱失败：" + ex.getMessage(),
                    "导入失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void showError(IOException error) {
        JOptionPane.showMessageDialog(this, error.getMessage(), "存读档", JOptionPane.ERROR_MESSAGE);
    }

    public BoardPanel getBoardPanel() {
        return boardPanel;
    }
}
