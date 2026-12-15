package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.account.AccountService.Session;
import edu.sustech.xiangqi.controller.ChessController;
import edu.sustech.xiangqi.model.AiPlayer;
import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.model.ChessManual;
import edu.sustech.xiangqi.model.MoveRecord;
import edu.sustech.xiangqi.network.LanListener;
import edu.sustech.xiangqi.network.LanSession;
import edu.sustech.xiangqi.persistence.SaveRepository;
import edu.sustech.xiangqi.view.UiComponents.FlatButton;
import edu.sustech.xiangqi.view.UiComponents.FlatButton.Variant;
import edu.sustech.xiangqi.view.UiComponents.RoundedPanel;
import edu.sustech.xiangqi.view.UiComponents.StatusBadge;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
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
    private static final int SIDEBAR_WIDTH = 272;

    private final Session session;
    private final Runnable onLogout;
    private final String baseTitle;
    private final BoardPanel boardPanel;
    private final Board board;
    private final ChessController controller;

    private final StatusBadge modeBadge = new StatusBadge("单机对弈");
    private final SideDot sideDot = new SideDot();
    private final JLabel status = new JLabel();
    private final JLabel redClockLabel = new JLabel("红 --:--");
    private final JLabel blackClockLabel = new JLabel("黑 --:--");
    private final JLabel lastMove = new JLabel();
    private final JLabel hintLabel = new JLabel("");
    private final JLabel materialLabel = new JLabel("");
    private final DefaultListModel<String> historyModel = new DefaultListModel<>();
    private final JList<String> historyList = new JList<>(historyModel);
    private final GameClock gameClock;

    private JPanel contentPanel;
    private JMenuBar menuBar;
    private JMenu gameMenu;
    private JMenu lanMenu;
    private JMenu timerMenu;
    private JMenu themeMenu;
    private JMenu accountMenu;
    private JLabel historyTitle;
    private JScrollPane historyScrollPane;

    private final FlatButton resign = new FlatButton("认输", Variant.DANGER);
    private final FlatButton draw = new FlatButton("提和", Variant.SECONDARY);
    private final FlatButton importButton = new FlatButton("导入棋谱", Variant.SECONDARY);
    private final FlatButton undo = new FlatButton("悔棋", Variant.SECONDARY);
    private final FlatButton aiButton = new FlatButton("人机：关", Variant.SECONDARY);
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
        this(board, session, saves, null);
    }

    public ChessFrame(Board board, Session session, SaveRepository saves, Runnable onLogout) {
        super(session.isGuest() ? "中国象棋 · 游客" : "中国象棋 · " + session.getUsername());
        this.session = session;
        this.onLogout = onLogout;
        this.baseTitle = getTitle();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        this.board = board;
        this.gameClock = new GameClock(this::refreshClocks, this::handleClockTimeout);
        boardPanel = new BoardPanel(board);
        controller = new ChessController(board, boardPanel, this::refreshStatus);
        controller.setAfterMove(this::maybeAiMove);
        controller.setOnMoveFailed(this::showMoveError);
        boardPanel.addMouseListener(controller);

        setupMenuBar(saves);

        // 左侧棋盘卡片
        RoundedPanel boardCard = new RoundedPanel(new GridBagLayout(), 12, true);
        boardCard.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        boardCard.add(boardPanel);

        // 右侧边栏（272px 固定宽度，三张卡片）
        JPanel sidebar = new JPanel(new BorderLayout(0, 12));
        sidebar.setOpaque(false);
        sidebar.setPreferredSize(new Dimension(SIDEBAR_WIDTH, 0));

        sidebar.add(buildStatusCard(), BorderLayout.NORTH);
        sidebar.add(buildHistoryCard(), BorderLayout.CENTER);
        sidebar.add(buildControlsCard(), BorderLayout.SOUTH);

        contentPanel = new JPanel(new BorderLayout(16, 0));
        contentPanel.setBackground(ViewStyle.BACKGROUND);
        contentPanel.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        contentPanel.add(boardCard, BorderLayout.CENTER);
        contentPanel.add(sidebar, BorderLayout.EAST);
        setContentPane(contentPanel);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                gameClock.stop();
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

    private void setupMenuBar(SaveRepository saves) {
        Font menuFont = ViewStyle.uiFont(Font.PLAIN, 13f);

        gameMenu = new JMenu("存档");
        gameMenu.setFont(menuFont);
        gameMenu.setForeground(ViewStyle.TEXT);
        JMenuItem save = new JMenuItem("保存当前棋局");
        save.setFont(menuFont);
        save.setEnabled(!session.isGuest());
        save.addActionListener(event -> {
            try {
                saves.save(session, board);
                JOptionPane.showMessageDialog(this, "棋局已保存。");
            } catch (IOException e) {
                showError(e);
            }
        });
        loadMenuItem.setFont(menuFont);
        loadMenuItem.setEnabled(!session.isGuest());
        loadMenuItem.addActionListener(event -> {
            try {
                saves.load(session, board);
                boardPanel.clearAnimations();
                gameClock.reset();
                controller.refreshGame();
                maybeAiMove();
            } catch (IOException e) {
                showError(e);
            }
        });
        gameMenu.add(save);
        gameMenu.add(loadMenuItem);

        lanMenu = new JMenu("联机");
        lanMenu.setFont(menuFont);
        lanMenu.setForeground(ViewStyle.TEXT);
        hostMenuItem.setFont(menuFont);
        joinMenuItem.setFont(menuFont);
        disconnectMenuItem.setFont(menuFont);
        hostMenuItem.addActionListener(event -> hostLanRoom());
        joinMenuItem.addActionListener(event -> joinLanRoom());
        disconnectMenuItem.setEnabled(false);
        disconnectMenuItem.addActionListener(event -> disconnectLan(true, null));
        lanMenu.add(hostMenuItem);
        lanMenu.add(joinMenuItem);
        lanMenu.addSeparator();
        lanMenu.add(disconnectMenuItem);

        timerMenu = new JMenu("计时");
        timerMenu.setFont(menuFont);
        timerMenu.setForeground(ViewStyle.TEXT);
        ButtonGroup timerGroup = new ButtonGroup();
        for (GameClock.TimeControl tc : GameClock.TimeControl.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(tc.toString(), tc == gameClock.getTimeControl());
            item.setFont(menuFont);
            item.addActionListener(event -> {
                gameClock.setTimeControl(tc);
                if (!board.isGameOver() && !gameClock.isUnlimited()) {
                    gameClock.start(board.isRedTurn());
                }
                refreshClocks();
            });
            timerGroup.add(item);
            timerMenu.add(item);
        }

        themeMenu = new JMenu("主题");
        themeMenu.setFont(menuFont);
        themeMenu.setForeground(ViewStyle.TEXT);
        ButtonGroup themeGroup = new ButtonGroup();
        for (ViewStyle.Theme theme : ViewStyle.Theme.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(theme.toString(), theme == ViewStyle.getTheme());
            item.setFont(menuFont);
            item.addActionListener(event -> {
                ViewStyle.setTheme(theme);
                applyTheme();
            });
            themeGroup.add(item);
            themeMenu.add(item);
        }

        accountMenu = new JMenu("账号");
        accountMenu.setFont(menuFont);
        accountMenu.setForeground(ViewStyle.TEXT);
        JMenuItem userInfoItem = new JMenuItem("当前：" + (session.isGuest() ? "游客" : session.getUsername()));
        userInfoItem.setFont(menuFont);
        userInfoItem.setEnabled(false);
        JMenuItem logoutItem = new JMenuItem("退出登录");
        logoutItem.setFont(menuFont);
        logoutItem.addActionListener(e -> handleLogout());
        accountMenu.add(userInfoItem);
        accountMenu.addSeparator();
        accountMenu.add(logoutItem);

        menuBar = new JMenuBar();
        menuBar.setBackground(ViewStyle.SURFACE);
        menuBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, ViewStyle.BORDER));
        menuBar.add(gameMenu);
        menuBar.add(lanMenu);
        menuBar.add(timerMenu);
        menuBar.add(themeMenu);
        menuBar.add(accountMenu);
        setJMenuBar(menuBar);
    }

    private void handleLogout() {
        String message = (lanConnected && lanSession != null)
                ? "当前处于局域网联机中，退出登录将断开联机并返回登录界面，确定要退出吗？"
                : "确定要退出当前账号并返回登录界面吗？";
        int choice = JOptionPane.showConfirmDialog(this, message, "退出登录",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        closePendingDialog();
        gameClock.stop();
        boardPanel.clearAnimations();
        if (lanSession != null) {
            lanSession.close();
            lanSession = null;
        }
        dispose();
        if (onLogout != null) {
            onLogout.run();
        }
    }

    private RoundedPanel buildStatusCard() {
        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 8), 12, false);
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setOpaque(false);
        topRow.add(modeBadge, BorderLayout.WEST);

        JPanel turnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        turnRow.setOpaque(false);
        status.setFont(ViewStyle.uiFont(Font.BOLD, 16f));
        status.setForeground(ViewStyle.TEXT);
        turnRow.add(sideDot);
        turnRow.add(status);

        JPanel clockRow = new JPanel(new GridLayout(1, 2, 8, 0));
        clockRow.setOpaque(false);
        redClockLabel.setFont(ViewStyle.uiFont(Font.PLAIN, 12.5f));
        blackClockLabel.setFont(ViewStyle.uiFont(Font.PLAIN, 12.5f));
        clockRow.add(redClockLabel);
        clockRow.add(blackClockLabel);

        JPanel centerBox = new JPanel(new BorderLayout(0, 6));
        centerBox.setOpaque(false);
        centerBox.add(turnRow, BorderLayout.NORTH);
        centerBox.add(clockRow, BorderLayout.SOUTH);

        lastMove.setFont(ViewStyle.uiFont(Font.PLAIN, 12.5f));
        lastMove.setForeground(ViewStyle.MUTED_TEXT);
        hintLabel.setFont(ViewStyle.uiFont(Font.PLAIN, 12.5f));
        hintLabel.setForeground(ViewStyle.RED_PIECE);
        hintLabel.setVisible(false);
        materialLabel.setFont(ViewStyle.uiFont(Font.PLAIN, 12.5f));
        materialLabel.setForeground(ViewStyle.MUTED_TEXT);
        materialLabel.setVisible(false);

        // 三行信息叠在状态卡片底部；不可见的标签不占空间
        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        lastMove.setAlignmentX(0.0f);
        hintLabel.setAlignmentX(0.0f);
        materialLabel.setAlignmentX(0.0f);
        bottom.add(lastMove);
        bottom.add(hintLabel);
        bottom.add(materialLabel);

        card.add(topRow, BorderLayout.NORTH);
        card.add(centerBox, BorderLayout.CENTER);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private RoundedPanel buildHistoryCard() {
        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 8), 12, false);
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        historyTitle = new JLabel("着法记录");
        historyTitle.setFont(ViewStyle.uiFont(Font.BOLD, 13f));
        historyTitle.setForeground(ViewStyle.MUTED_TEXT);
        card.add(historyTitle, BorderLayout.NORTH);

        historyList.setFont(ViewStyle.uiFont(Font.PLAIN, 13f));
        historyList.setForeground(ViewStyle.TEXT);
        historyList.setBackground(ViewStyle.SURFACE);
        historyList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        historyList.setSelectionBackground(ViewStyle.ACCENT_SOFT);
        historyList.setSelectionForeground(ViewStyle.TEXT);
        historyList.setFixedCellHeight(24);

        historyScrollPane = new JScrollPane(historyList);
        historyScrollPane.setBorder(BorderFactory.createEmptyBorder());
        historyScrollPane.getViewport().setBackground(ViewStyle.SURFACE);
        card.add(historyScrollPane, BorderLayout.CENTER);
        return card;
    }

    private RoundedPanel buildControlsCard() {
        RoundedPanel card = new RoundedPanel(new GridLayout(0, 1, 0, 8), 12, false);
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        FlatButton restart = new FlatButton("重开一局", Variant.SECONDARY);
        restart.addActionListener(event -> {
            if (lanConnected && lanSession != null) {
                if (confirm("向对手 " + opponentName + " 发送重开一局请求？")) {
                    lanSession.sendRestartRequest();
                }
            } else {
                board.reset();
                boardPanel.clearAnimations();
                gameClock.reset();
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
        undo.addActionListener(event -> undoMove());

        difficultyBox.setSelectedItem(AiPlayer.Difficulty.NORMAL);
        difficultyBox.setFont(ViewStyle.uiFont(Font.PLAIN, 13f));
        difficultyBox.setBackground(ViewStyle.SURFACE);
        difficultyBox.setForeground(ViewStyle.TEXT);
        difficultyBox.addActionListener(event -> {
            if (aiEnabled) {
                refreshStatus();
            }
        });

        JPanel aiRow = new JPanel(new BorderLayout(8, 0));
        aiRow.setOpaque(false);
        aiRow.add(aiButton, BorderLayout.CENTER);
        aiRow.add(difficultyBox, BorderLayout.EAST);

        JPanel midRow = new JPanel(new GridLayout(1, 2, 8, 0));
        midRow.setOpaque(false);
        midRow.add(importButton);
        midRow.add(restart);

        JPanel endRow = new JPanel(new GridLayout(1, 2, 8, 0));
        endRow.setOpaque(false);
        endRow.add(draw);
        endRow.add(resign);

        card.add(aiRow);
        card.add(midRow);
        card.add(endRow);
        card.add(undo);
        return card;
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
        javax.swing.JTextField portField = new javax.swing.JTextField(String.valueOf(LanSession.DEFAULT_PORT), 10);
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
        javax.swing.JTextField hostField = new javax.swing.JTextField("127.0.0.1", 14);
        javax.swing.JTextField portField = new javax.swing.JTextField(String.valueOf(LanSession.DEFAULT_PORT), 10);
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
        JPanel container = new JPanel(new BorderLayout(0, 12));
        container.setBackground(ViewStyle.BACKGROUND);
        container.setBorder(BorderFactory.createEmptyBorder(16, 20, 14, 20));

        JLabel label = new JLabel(message);
        label.setFont(ViewStyle.uiFont(Font.PLAIN, 13f));
        label.setForeground(ViewStyle.TEXT);
        container.add(label, BorderLayout.CENTER);

        FlatButton cancel = new FlatButton("取消", Variant.SECONDARY);
        cancel.addActionListener(e -> disconnectLan(true, null));
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        btnPanel.setOpaque(false);
        btnPanel.add(cancel);
        container.add(btnPanel, BorderLayout.SOUTH);

        dialog.setContentPane(container);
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
                    boardPanel.clearAnimations();
                    gameClock.reset();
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
                        boardPanel.animateMove(board.getLastMove());
                        if (!board.isGameOver() && board.isInCheck(board.isRedTurn())) {
                            boardPanel.showCheckBanner();
                        }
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
                        boardPanel.clearAnimations();
                        gameClock.reset();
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
                        boardPanel.clearAnimations();
                        gameClock.reset();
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
        boardPanel.clearAnimations();
        gameClock.reset();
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
        undo.setEnabled(!active && !aiThinking && !board.getHistory().isEmpty());
        setTitle(lanConnected
                ? baseTitle + " [联机 · 对手: " + opponentName + " · 我方" + side(localIsRed) + "]"
                : baseTitle);
        materialLabel.setVisible(aiEnabled && !lanConnected);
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
        hintLabel.setText("");
        hintLabel.setVisible(false);
        updateMaterial();
        boolean red = board.isRedTurn();
        if (lanConnected) {
            modeBadge.setText("局域网联机 · 我方" + side(localIsRed));
            modeBadge.setBadgeStyle(ViewStyle.ACCENT_SOFT, ViewStyle.ACCENT);
        } else if (aiEnabled) {
            modeBadge.setText("人机对战 · " + difficultyBox.getSelectedItem());
            modeBadge.setBadgeStyle(ViewStyle.ACCENT_SOFT, ViewStyle.ACCENT);
        } else {
            modeBadge.setText("单机对弈");
            modeBadge.setBadgeStyle(ViewStyle.SURFACE_MUTED, ViewStyle.MUTED_TEXT);
        }

        String turnHint = board.isGameOver() ? ""
                : lanConnected ? (red == localIsRed ? " · 轮到你" : " · 等待对手")
                : aiEnabled ? (aiThinking ? " · 电脑思考中..." : (red ? " · 轮到你" : " · 电脑走棋"))
                : "";
        boolean inCheck = !board.isGameOver() && board.isInCheck(red);

        status.setText(switch (board.getResult()) {
            case ONGOING -> side(red) + "走棋" + (inCheck ? " · 被将军" : "") + turnHint;
            case RED_WIN -> "红方胜 · " + board.getResultReason();
            case BLACK_WIN -> "黑方胜 · " + board.getResultReason();
            case DRAW -> "和棋 · " + board.getResultReason();
        });
        status.setForeground(inCheck || board.getResult() == Board.GameResult.RED_WIN
                ? ViewStyle.RED_PIECE : ViewStyle.TEXT);
        sideDot.setSide(red, board.getResult());

        var move = board.getLastMove();
        lastMove.setText(move == null ? "上一步：—" : "上一步：" + move.getMovedPieceName() + " " + move);
        resign.setEnabled(!board.isGameOver());
        draw.setEnabled(!board.isGameOver());
        undo.setEnabled(!lanConnected && !aiThinking && !board.getHistory().isEmpty());

        // 同步右侧着法记录列表
        List<MoveRecord> history = board.getHistory();
        historyModel.clear();
        for (int i = 0; i < history.size(); i++) {
            MoveRecord m = history.get(i);
            historyModel.addElement(String.format("%02d. %s %s", i + 1, m.getMovedPieceName(), m));
        }
        if (!historyModel.isEmpty()) {
            historyList.ensureIndexIsVisible(historyModel.getSize() - 1);
        }

        if (board.isGameOver()) {
            gameClock.stop();
        } else if (!gameClock.isUnlimited()) {
            gameClock.switchTurn(red);
        }
        refreshClocks();
    }

    private void refreshClocks() {
        boolean ongoing = !board.isGameOver() && !gameClock.isUnlimited();
        boolean redTurn = board.isRedTurn();
        redClockLabel.setText("红 " + gameClock.formatTime(true));
        blackClockLabel.setText("黑 " + gameClock.formatTime(false));

        redClockLabel.setFont(ViewStyle.uiFont(ongoing && redTurn ? Font.BOLD : Font.PLAIN, 12.5f));
        blackClockLabel.setFont(ViewStyle.uiFont(ongoing && !redTurn ? Font.BOLD : Font.PLAIN, 12.5f));

        redClockLabel.setForeground(gameClock.isLowTime(true) ? ViewStyle.RED_PIECE
                : (ongoing && redTurn ? ViewStyle.TEXT : ViewStyle.MUTED_TEXT));
        blackClockLabel.setForeground(gameClock.isLowTime(false) ? ViewStyle.RED_PIECE
                : (ongoing && !redTurn ? ViewStyle.TEXT : ViewStyle.MUTED_TEXT));
    }

    private void handleClockTimeout(boolean timedOutRed) {
        if (board.isGameOver()) {
            return;
        }
        board.resign(timedOutRed);
        controller.refreshGame();
        JOptionPane.showMessageDialog(this, side(timedOutRed) + "超时判负！",
                "对局结束", JOptionPane.INFORMATION_MESSAGE);
    }

    private void applyTheme() {
        contentPanel.setBackground(ViewStyle.BACKGROUND);
        menuBar.setBackground(ViewStyle.SURFACE);
        menuBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, ViewStyle.BORDER));
        gameMenu.setForeground(ViewStyle.TEXT);
        lanMenu.setForeground(ViewStyle.TEXT);
        timerMenu.setForeground(ViewStyle.TEXT);
        themeMenu.setForeground(ViewStyle.TEXT);
        accountMenu.setForeground(ViewStyle.TEXT);

        lastMove.setForeground(ViewStyle.MUTED_TEXT);
        historyTitle.setForeground(ViewStyle.MUTED_TEXT);
        historyList.setForeground(ViewStyle.TEXT);
        historyList.setBackground(ViewStyle.SURFACE);
        historyList.setSelectionBackground(ViewStyle.ACCENT_SOFT);
        historyList.setSelectionForeground(ViewStyle.TEXT);
        historyScrollPane.getViewport().setBackground(ViewStyle.SURFACE);

        difficultyBox.setBackground(ViewStyle.SURFACE);
        difficultyBox.setForeground(ViewStyle.TEXT);

        boardPanel.applyTheme();
        refreshStatus();
        repaint();
    }

    /** 显示棋规拒绝这次走棋的具体原因。 */
    private void showMoveError() {
        String reason = board.getLastMoveError();
        hintLabel.setText(reason.isEmpty() ? "" : "走棋失败：" + reason);
        hintLabel.setVisible(!reason.isEmpty());
    }

    /** 子力差实时显示，仅人机对战模式下可见；与 AiPlayer 共用同一份子力估值。 */
    private void updateMaterial() {
        if (!aiEnabled || lanConnected) {
            materialLabel.setVisible(false);
            return;
        }
        int red = AiPlayer.material(board, true);
        int black = AiPlayer.material(board, false);
        int diff = red - black;
        materialLabel.setText("子力 红 " + red + " / 黑 " + black
                + " · 差 " + (diff > 0 ? "+" : "") + diff);
        materialLabel.setForeground(diff > 0 ? ViewStyle.RED_PIECE
                : diff < 0 ? ViewStyle.BLACK_PIECE : ViewStyle.MUTED_TEXT);
        materialLabel.setVisible(true);
    }

    // ---------- 悔棋 ----------

    /** 撤销最后一步；人机模式下再撤电脑那步，回到玩家（红方）走棋。 */
    private void undoMove() {
        if (lanConnected || lanSession != null) {
            JOptionPane.showMessageDialog(this, "联机对弈中不能悔棋。");
            return;
        }
        if (aiThinking || board.getHistory().isEmpty()) {
            return;
        }
        board.undo();
        if (aiEnabled && !board.isRedTurn() && !board.getHistory().isEmpty()) {
            board.undo();
        }
        boardPanel.clearAnimations();
        controller.refreshGame();
    }

    // ---------- 人机对战 ----------

    private void toggleAi() {
        if (lanConnected || lanSession != null) {
            JOptionPane.showMessageDialog(this, "联机中不能开启人机对战。");
            return;
        }
        aiEnabled = !aiEnabled;
        aiButton.setText(aiEnabled ? "人机：开" : "人机：关");
        aiButton.setVariant(aiEnabled ? Variant.PRIMARY : Variant.SECONDARY);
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
        undo.setEnabled(false);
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
                    if (board.tryMove(move[0], move[1], move[2], move[3])) {
                        boardPanel.animateMove(board.getLastMove());
                        if (!board.isGameOver() && board.isInCheck(board.isRedTurn())) {
                            boardPanel.showCheckBanner();
                        }
                    }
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

    private void importManual() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            Path path = chooser.getSelectedFile().toPath();
            byte[] bytes = Files.readAllBytes(path);
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (text.indexOf('\uFFFD') >= 0) {
                text = new String(bytes, Charset.forName("GBK"));
            }
            ChessManual.ImportResult result = ChessManual.importTo(board, text);
            if (result.isSuccess()) {
                boardPanel.clearAnimations();
                gameClock.reset();
            }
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

    /** 左侧状态指示小圆点（红方朱砂红 / 黑方玄墨 / 和棋淡墨）。 */
    private static final class SideDot extends JComponent {
        private Color color = ViewStyle.RED_PIECE;

        SideDot() {
            setPreferredSize(new Dimension(10, 10));
        }

        void setSide(boolean redTurn, Board.GameResult result) {
            this.color = switch (result) {
                case ONGOING -> redTurn ? ViewStyle.RED_PIECE : ViewStyle.BLACK_PIECE;
                case RED_WIN -> ViewStyle.RED_PIECE;
                case BLACK_WIN -> ViewStyle.BLACK_PIECE;
                case DRAW -> ViewStyle.MUTED_TEXT;
            };
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.fillOval(0, 0, getWidth(), getHeight());
            g.dispose();
        }
    }
}
