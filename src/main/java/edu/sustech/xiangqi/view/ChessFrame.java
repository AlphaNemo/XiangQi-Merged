package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.account.AccountService.Session;
import edu.sustech.xiangqi.controller.ChessController;
import edu.sustech.xiangqi.model.AiPlayer;
import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.model.ChessManual;
import edu.sustech.xiangqi.network.LanListener;
import edu.sustech.xiangqi.network.LanSession;
import edu.sustech.xiangqi.persistence.SaveRepository;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ChessFrame extends JFrame {
    private static final long serialVersionUID = 1L;

    private final Session session;
    private final String baseTitle;
    private final BoardPanel boardPanel;
    private final Board board;
    private final ChessController controller;
    private final JLabel status = new JLabel();
    private final JLabel lastMove = new JLabel();
    private final JButton resign = new JButton("认输");
    private final JButton draw = new JButton("提和");
    private final JButton importButton = new JButton("导入棋谱");
    private final JButton aiButton = new JButton("人机对战：关");
    private final JComboBox<AiPlayer.Difficulty> difficultyBox =
            new JComboBox<>(AiPlayer.Difficulty.values());
    private final JMenuItem loadMenuItem = new JMenuItem("读取存档");
    private final JMenuItem hostMenuItem = new JMenuItem("创建局域网房间");
    private final JMenuItem joinMenuItem = new JMenuItem("加入局域网房间");
    private final JMenuItem disconnectMenuItem = new JMenuItem("断开联机");

    private LanSession lanSession;
    private boolean lanConnected;
    private boolean aiEnabled;
    private boolean aiThinking;
    private boolean localIsRed;
    private String opponentName;
    private JDialog pendingDialog;

    public ChessFrame(Board board, Session session, SaveRepository saves) {
        super(session.isGuest() ? "中国象棋 · 游客" : "中国象棋 · " + session.getUsername());
        this.session = session;
        this.baseTitle = getTitle();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        this.board = board;
        boardPanel = new BoardPanel(board);
        controller = new ChessController(board, boardPanel, this::refreshStatus);
        controller.setAfterMove(this::maybeAiMove);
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
        loadMenuItem.setEnabled(!session.isGuest());
        loadMenuItem.addActionListener(event -> {
            try {
                saves.load(session, board);
                controller.refreshGame();
                maybeAiMove();
            } catch (IOException e) {
                showError(e);
            }
        });
        game.add(save);
        game.add(loadMenuItem);

        JMenu lanMenu = new JMenu("联机");
        hostMenuItem.addActionListener(event -> hostLanRoom());
        joinMenuItem.addActionListener(event -> joinLanRoom());
        disconnectMenuItem.setEnabled(false);
        disconnectMenuItem.addActionListener(event -> disconnectLan(true, null));
        lanMenu.add(hostMenuItem);
        lanMenu.add(joinMenuItem);
        lanMenu.addSeparator();
        lanMenu.add(disconnectMenuItem);

        JMenuBar menu = new JMenuBar();
        menu.add(game);
        menu.add(lanMenu);
        setJMenuBar(menu);

        JButton restart = new JButton("重开一局");
        restart.addActionListener(event -> {
            if (lanConnected && lanSession != null) {
                if (confirm("向对手 " + opponentName + " 发送重开一局请求？")) {
                    lanSession.sendRestartRequest();
                }
            } else {
                board.reset();
                controller.refreshGame();
            }
        });
        resign.addActionListener(event -> {
            if (lanConnected && lanSession != null) {
                if (confirm("确认认输？")) {
                    board.resign(localIsRed);
                    lanSession.sendResign();
                    controller.refreshGame();
                }
            } else {
                boolean red = board.isRedTurn();
                if (confirm(side(red) + "确认认输？")) {
                    board.resign(red);
                    controller.refreshGame();
                }
            }
        });
        draw.addActionListener(event -> {
            if (lanConnected && lanSession != null) {
                if (confirm("向对手 " + opponentName + " 发起提和？")) {
                    lanSession.sendDrawOffer();
                }
            } else {
                boolean red = board.isRedTurn();
                if (confirm(side(red) + "提和，" + side(!red) + "是否同意？")) {
                    board.requestDraw(red);
                    board.requestDraw(!red);
                    controller.refreshGame();
                }
            }
        });
        importButton.addActionListener(event -> importManual());
        aiButton.addActionListener(event -> toggleAi());
        difficultyBox.setSelectedItem(AiPlayer.Difficulty.NORMAL);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        controls.setOpaque(false);
        controls.add(restart);
        controls.add(importButton);
        controls.add(aiButton);
        controls.add(new JLabel("难度"));
        controls.add(difficultyBox);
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

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (lanSession != null) {
                    lanSession.close();
                }
            }
        });

        refreshStatus();
        pack();
        setResizable(false);
        setLocationRelativeTo(null);
    }

    private String localPlayerName() {
        return session.isGuest() ? "游客" : session.getUsername();
    }

    private void hostLanRoom() {
        if (lanSession != null) {
            return;
        }
        if (aiEnabled || aiThinking) {
            JOptionPane.showMessageDialog(this, "请先关闭人机对战再进行联机。");
            return;
        }
        JTextField portField = new JTextField(String.valueOf(LanSession.DEFAULT_PORT), 10);
        JComboBox<String> sideBox = new JComboBox<>(new String[]{"执红（先手）", "执黑（后手）"});
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 8));
        panel.add(new JLabel("监听端口："));
        panel.add(portField);
        panel.add(new JLabel("我方执子："));
        panel.add(sideBox);

        if (JOptionPane.showConfirmDialog(this, panel, "创建局域网房间",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }

        int port = parsePort(portField.getText());
        if (port < 0) {
            JOptionPane.showMessageDialog(this, "端口号必须是 1024~65535 之间的整数。", "创建房间失败", JOptionPane.ERROR_MESSAGE);
            return;
        }

        boolean hostIsRed = sideBox.getSelectedIndex() == 0;
        try {
            lanSession = LanSession.host(port, localPlayerName(), hostIsRed, createLanListener());
            List<String> ips = LanSession.getLocalLanAddresses();
            String ipText = ips.isEmpty() ? "127.0.0.1（未检测到局域网网卡）" : String.join(" / ", ips);
            showPendingDialog("等待对手加入",
                    "<html>房间已创建（我方：" + side(hostIsRed) + "）<br/>本机 IP：" + ipText
                            + "<br/>端口：" + port + "<br/>等待对手连接中...</html>");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "无法监听端口 " + port + "：" + ex.getMessage(),
                    "创建房间失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void joinLanRoom() {
        if (lanSession != null) {
            return;
        }
        if (aiEnabled || aiThinking) {
            JOptionPane.showMessageDialog(this, "请先关闭人机对战再进行联机。");
            return;
        }
        JTextField hostField = new JTextField("127.0.0.1", 14);
        JTextField portField = new JTextField(String.valueOf(LanSession.DEFAULT_PORT), 10);
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 8));
        panel.add(new JLabel("房主 IP："));
        panel.add(hostField);
        panel.add(new JLabel("端口："));
        panel.add(portField);

        if (JOptionPane.showConfirmDialog(this, panel, "加入局域网房间",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }

        String host = hostField.getText().trim();
        if (host.isEmpty()) {
            JOptionPane.showMessageDialog(this, "请输入房主 IP 地址。", "加入房间失败", JOptionPane.ERROR_MESSAGE);
            return;
        }
        int port = parsePort(portField.getText());
        if (port < 0) {
            JOptionPane.showMessageDialog(this, "端口号必须是 1024~65535 之间的整数。", "加入房间失败", JOptionPane.ERROR_MESSAGE);
            return;
        }

        lanSession = LanSession.join(host, port, localPlayerName(), createLanListener());
        showPendingDialog("正在连接房主", "正在连接 " + host + ":" + port + " ...");
    }

    private void showPendingDialog(String title, String message) {
        closePendingDialog();
        JDialog dialog = new JDialog(this, title, false);
        JLabel label = new JLabel(message);
        label.setBorder(BorderFactory.createEmptyBorder(14, 18, 10, 18));
        JButton cancel = new JButton("取消");
        cancel.addActionListener(e -> disconnectLan(true, null));
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        btnPanel.add(cancel);
        dialog.setLayout(new BorderLayout());
        dialog.add(label, BorderLayout.CENTER);
        dialog.add(btnPanel, BorderLayout.SOUTH);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (!lanConnected) {
                    disconnectLan(true, null);
                }
            }
        });
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);
        pendingDialog = dialog;
        hostMenuItem.setEnabled(false);
        joinMenuItem.setEnabled(false);
        disconnectMenuItem.setEnabled(true);
        dialog.setVisible(true);
    }

    private void closePendingDialog() {
        if (pendingDialog != null) {
            pendingDialog.dispose();
            pendingDialog = null;
        }
    }

    private LanListener createLanListener() {
        return new LanListener() {
            @Override
            public void onConnected(String opponent, boolean isRed) {
                SwingUtilities.invokeLater(() -> {
                    closePendingDialog();
                    lanConnected = true;
                    localIsRed = isRed;
                    opponentName = opponent;
                    board.reset();
                    boardPanel.setFlipped(!isRed);
                    controller.setNetworkMode(isRed, (fr, fc, tr, tc) -> {
                        if (lanSession != null) {
                            lanSession.sendMove(fr, fc, tr, tc);
                        }
                    });
                    updateLanControls();
                    controller.refreshGame();
                });
            }

            @Override
            public void onMove(int fromRow, int fromCol, int toRow, int toCol) {
                SwingUtilities.invokeLater(() -> {
                    if (lanConnected && board.tryMove(fromRow, fromCol, toRow, toCol)) {
                        controller.refreshGame();
                    }
                });
            }

            @Override
            public void onResign() {
                SwingUtilities.invokeLater(() -> {
                    if (lanConnected) {
                        board.resign(!localIsRed);
                        controller.refreshGame();
                        JOptionPane.showMessageDialog(ChessFrame.this, "对手 " + opponentName + " 已认输。");
                    }
                });
            }

            @Override
            public void onDrawOffer() {
                SwingUtilities.invokeLater(() -> {
                    if (!lanConnected || lanSession == null) {
                        return;
                    }
                    boolean accept = confirm("对手 " + opponentName + " 提议和棋，是否同意？");
                    lanSession.sendDrawResponse(accept);
                    if (accept) {
                        board.requestDraw(true);
                        board.requestDraw(false);
                        controller.refreshGame();
                    }
                });
            }

            @Override
            public void onDrawResponse(boolean accepted) {
                SwingUtilities.invokeLater(() -> {
                    if (!lanConnected) {
                        return;
                    }
                    if (accepted) {
                        board.requestDraw(true);
                        board.requestDraw(false);
                        controller.refreshGame();
                        JOptionPane.showMessageDialog(ChessFrame.this, "对手同意和棋。");
                    } else {
                        JOptionPane.showMessageDialog(ChessFrame.this, "对手拒绝了你的提和请求。");
                    }
                });
            }

            @Override
            public void onRestartRequest() {
                SwingUtilities.invokeLater(() -> {
                    if (!lanConnected || lanSession == null) {
                        return;
                    }
                    boolean accept = confirm("对手 " + opponentName + " 请求重开一局，是否同意？");
                    lanSession.sendRestartResponse(accept);
                    if (accept) {
                        board.reset();
                        controller.refreshGame();
                    }
                });
            }

            @Override
            public void onRestartResponse(boolean accepted) {
                SwingUtilities.invokeLater(() -> {
                    if (!lanConnected) {
                        return;
                    }
                    if (accepted) {
                        board.reset();
                        controller.refreshGame();
                        JOptionPane.showMessageDialog(ChessFrame.this, "对手同意重开一局。");
                    } else {
                        JOptionPane.showMessageDialog(ChessFrame.this, "对手拒绝了重开请求。");
                    }
                });
            }

            @Override
            public void onDisconnected(String reason) {
                SwingUtilities.invokeLater(() -> disconnectLan(false, reason));
            }
        };
    }

    private void disconnectLan(boolean initiatedByLocal, String reason) {
        closePendingDialog();
        LanSession current = this.lanSession;
        this.lanSession = null;
        boolean wasConnected = this.lanConnected;
        this.lanConnected = false;
        this.opponentName = null;
        if (current != null && initiatedByLocal) {
            current.close();
        }
        boardPanel.setFlipped(false);
        controller.setNetworkMode(null, null);
        updateLanControls();
        refreshStatus();
        if (!initiatedByLocal && reason != null && !reason.isBlank()) {
            JOptionPane.showMessageDialog(this, reason + (wasConnected ? "，已切换回单机模式。" : ""),
                    "联机提示", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void updateLanControls() {
        boolean active = lanSession != null;
        hostMenuItem.setEnabled(!active);
        joinMenuItem.setEnabled(!active);
        disconnectMenuItem.setEnabled(active);
        loadMenuItem.setEnabled(!session.isGuest() && !lanConnected && !aiThinking);
        importButton.setEnabled(!lanConnected && !aiThinking);
        aiButton.setEnabled(!active && !aiThinking);
        difficultyBox.setEnabled(!active && !aiThinking);
        setTitle(lanConnected
                ? baseTitle + " [联机 · 对手: " + opponentName + " · 我方" + side(localIsRed) + "]"
                : baseTitle);
    }

    private static int parsePort(String text) {
        try {
            int p = Integer.parseInt(text.trim());
            return (p >= 1024 && p <= 65535) ? p : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void refreshStatus() {
        boolean red = board.isRedTurn();
        String prefix = lanConnected ? "联机(" + side(localIsRed) + ") · "
                : (aiEnabled ? "人机(" + difficultyBox.getSelectedItem() + ") · " : "");
        String turnHint = board.isGameOver() ? ""
                : lanConnected ? (red == localIsRed ? "（轮到你）" : "（等待对手）")
                : aiEnabled ? (aiThinking ? "（电脑思考中...）" : (red ? "（轮到你）" : "（电脑走棋）"))
                : "";
        status.setText(prefix + switch (board.getResult()) {
            case ONGOING -> side(red) + "走棋" + (board.isInCheck(red) ? " · 被将军" : "") + turnHint;
            case RED_WIN -> "红方胜 · " + board.getResultReason();
            case BLACK_WIN -> "黑方胜 · " + board.getResultReason();
            case DRAW -> "和棋 · " + board.getResultReason();
        });
        var move = board.getLastMove();
        lastMove.setText(move == null ? "上一步：—" : "上一步：" + move.getMovedPieceName() + " " + move);
        resign.setEnabled(!board.isGameOver());
        draw.setEnabled(!board.isGameOver());
    }

    // ---------- 人机对战 ----------

    private void toggleAi() {
        if (lanConnected || lanSession != null) {
            JOptionPane.showMessageDialog(this, "联机中不能开启人机对战。");
            return;
        }
        aiEnabled = !aiEnabled;
        aiButton.setText(aiEnabled ? "人机对战：开" : "人机对战：关");
        controller.setHumanSide(aiEnabled ? true : null);
        maybeAiMove();
        refreshStatus();
    }

    /** 轮到黑方且开启人机时，让电脑走一步；计算放在后台线程避免卡住界面。 */
    private void maybeAiMove() {
        if (!aiEnabled || aiThinking || lanConnected || board.isGameOver() || board.isRedTurn()) {
            return;
        }
        aiThinking = true;
        aiButton.setEnabled(false);
        importButton.setEnabled(false);
        difficultyBox.setEnabled(false);
        loadMenuItem.setEnabled(false);
        refreshStatus();

        AiPlayer.Difficulty level = (AiPlayer.Difficulty) difficultyBox.getSelectedItem();
        new Thread(() -> {
            int[] move = AiPlayer.chooseMove(board, false, level);
            SwingUtilities.invokeLater(() -> {
                aiThinking = false;
                aiButton.setEnabled(true);
                importButton.setEnabled(!lanConnected);
                difficultyBox.setEnabled(!lanConnected);
                loadMenuItem.setEnabled(!session.isGuest() && !lanConnected);
                if (aiEnabled && !lanConnected && !board.isGameOver() && !board.isRedTurn()
                        && move != null) {
                    board.tryMove(move[0], move[1], move[2], move[3]);
                }
                controller.refreshGame();
            });
        }, "xiangqi-ai").start();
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
            if (result.isSuccess()) {
                maybeAiMove();
            }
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
