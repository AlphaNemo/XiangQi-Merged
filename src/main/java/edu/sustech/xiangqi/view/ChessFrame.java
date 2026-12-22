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
import edu.sustech.xiangqi.persistence.StatsRepository;
import edu.sustech.xiangqi.view.UiComponents.FlatButton;
import edu.sustech.xiangqi.view.UiComponents.FlatButton.Variant;
import edu.sustech.xiangqi.view.UiComponents.RoundedPanel;
import edu.sustech.xiangqi.view.UiComponents.StatusBadge;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JCheckBoxMenuItem;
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
    private final StatsRepository stats;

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
    private JMenu soundMenu;
    private JMenu accountMenu;
    private JMenuItem statsMenuItem;
    private JLabel historyTitle;
    private JScrollPane historyScrollPane;

    private final FlatButton resign = new FlatButton("认输", Variant.DANGER);
    private final FlatButton draw = new FlatButton("提和", Variant.SECONDARY);
    private final FlatButton importButton = new FlatButton("导入棋谱", Variant.SECONDARY);
    private final FlatButton undo = new FlatButton("悔棋", Variant.SECONDARY);
    private final FlatButton aiButton = new FlatButton("人机：关", Variant.SECONDARY);
    private final JComboBox<AiPlayer.Difficulty> difficultyBox =
            new JComboBox<>(AiPlayer.Difficulty.values());

    private final JCheckBoxMenuItem soundItem =
            new JCheckBoxMenuItem("行棋音效", SoundPlayer.isEnabled());

    private final JMenuItem loadMenuItem = new JMenuItem("读取存档");
    private final JMenuItem hostMenuItem = new JMenuItem("创建局域网房间");
    private final JMenuItem joinMenuItem = new JMenuItem("加入局域网房间");
    private final JMenuItem chatMenuItem = new JMenuItem("联机聊天");
    private final JMenuItem disconnectMenuItem = new JMenuItem("断开联机");

    private final FlatButton replayStartBtn = createReplayButton("|<", "开局");
    private final FlatButton replayPrevBtn = createReplayButton("<", "上一步");
    private final FlatButton replayPlayBtn = createReplayButton("播", "自动播放 / 暂停");
    private final FlatButton replayNextBtn = createReplayButton(">", "下一步");
    private final FlatButton replayEndBtn = createReplayButton(">|", "终局 / 退出复盘");
    private final javax.swing.Timer replayTimer;
    private boolean replayMode;
    private int replayStep;
    private boolean updatingHistory;

    private JDialog chatDialog;
    private javax.swing.JTextArea chatArea;
    private final StringBuilder chatLog = new StringBuilder();

    private LanSession lanSession;
    private boolean lanConnected;
    private boolean aiEnabled;
    private boolean aiThinking;
    private boolean localIsRed;
    private String opponentName;
    private JDialog pendingDialog;
    // 战绩统计：一局开始时间与「本局结果已入账」标记，避免重绘重复计数
    private long gameStartMs;
    private boolean resultRecorded;

    public ChessFrame(Board board, Session session, SaveRepository saves) {
        this(board, session, saves, null);
    }

    public ChessFrame(Board board, Session session, SaveRepository saves, Runnable onLogout) {
        this(board, session, saves,
                new StatsRepository(Path.of(System.getProperty("user.home"), ".xiangqi", "stats")), onLogout);
    }

    public ChessFrame(Board board, Session session, SaveRepository saves,
                      StatsRepository stats, Runnable onLogout) {
        super(session.isGuest() ? "中国象棋 · 游客" : "中国象棋 · " + session.getUsername());
        this.session = session;
        this.stats = stats;
        this.onLogout = onLogout;
        this.baseTitle = getTitle();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        this.board = board;
        this.gameClock = new GameClock(this::refreshClocks, this::handleClockTimeout);
        this.replayTimer = new javax.swing.Timer(1400, e -> stepReplayForward());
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
                replayTimer.stop();
                closeChatDialog();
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
        save.setEnabled(!session.isGuest()); // 游客禁止存档
        save.addActionListener(event -> {
            try {
                saves.save(session, board);
                UiComponents.showMessage(this, "保存成功", "棋局已保存。");
            } catch (IOException e) {
                showError(e);
            }
        });
        loadMenuItem.setFont(menuFont);
        loadMenuItem.setEnabled(!session.isGuest()); // 游客禁止读档
        loadMenuItem.addActionListener(event -> {
            try {
                // 恢复棋盘后依次清理残留动画、重置计时、同步界面并衔接 AI 回合
                saves.load(session, board);
                boardPanel.clearAnimations();
                gameClock.reset();
                gameStartMs = System.currentTimeMillis();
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
        chatMenuItem.setFont(menuFont);
        disconnectMenuItem.setFont(menuFont);
        hostMenuItem.addActionListener(event -> hostLanRoom());
        joinMenuItem.addActionListener(event -> joinLanRoom());
        chatMenuItem.setEnabled(false);
        chatMenuItem.addActionListener(event -> showChatDialog());
        disconnectMenuItem.setEnabled(false);
        disconnectMenuItem.addActionListener(event -> disconnectLan(true, null));
        lanMenu.add(hostMenuItem);
        lanMenu.add(joinMenuItem);
        lanMenu.add(chatMenuItem);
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

        soundMenu = new JMenu("音效");
        soundMenu.setFont(menuFont);
        soundMenu.setForeground(ViewStyle.TEXT);
        soundItem.setFont(menuFont);
        soundItem.addActionListener(event -> SoundPlayer.setEnabled(soundItem.isSelected()));
        soundMenu.add(soundItem);

        accountMenu = new JMenu("账号");
        accountMenu.setFont(menuFont);
        accountMenu.setForeground(ViewStyle.TEXT);
        JMenuItem userInfoItem = new JMenuItem("当前：" + (session.isGuest() ? "游客" : session.getUsername()));
        userInfoItem.setFont(menuFont);
        userInfoItem.setEnabled(false);
        statsMenuItem = new JMenuItem("战绩统计");
        statsMenuItem.setFont(menuFont);
        statsMenuItem.setEnabled(!session.isGuest());
        statsMenuItem.addActionListener(e -> showStats());
        updateStatsMenu();
        JMenuItem logoutItem = new JMenuItem("退出登录");
        logoutItem.setFont(menuFont);
        logoutItem.addActionListener(e -> handleLogout());
        accountMenu.add(userInfoItem);
        accountMenu.add(statsMenuItem);
        accountMenu.addSeparator();
        accountMenu.add(logoutItem);

        menuBar = new JMenuBar();
        menuBar.setBackground(ViewStyle.SURFACE);
        menuBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, ViewStyle.BORDER));
        menuBar.add(gameMenu);
        menuBar.add(lanMenu);
        menuBar.add(timerMenu);
        menuBar.add(themeMenu);
        menuBar.add(soundMenu);
        menuBar.add(accountMenu);
        setJMenuBar(menuBar);
    }

    /** 账号菜单上显示战绩简写；读取失败时保留基础标题。 */
    private void updateStatsMenu() {
        if (session.isGuest()) {
            statsMenuItem.setText("战绩统计（需登录）");
            return;
        }
        try {
            statsMenuItem.setText("战绩统计 · " + stats.load(session).summary());
        } catch (IOException e) {
            statsMenuItem.setText("战绩统计");
        }
    }

    /** 打开战绩统计对话框；游客菜单项已禁用。 */
    private void showStats() {
        try {
            StatsRepository.Stats data = stats.load(session);
            String text = String.format(
                    "账号：%s%n总局数：%d%n胜 / 负 / 和：%d / %d / %d%n胜率：%.1f%%%n"
                            + "累计对局时长：%s%n最近一局：%s · %s%n%n"
                            + "统计口径：联机按本地方、人机按玩家（红方）、单机按红方；"
                            + "时长按本窗口内的对局计时。",
                    session.getUsername(), data.getGames(), data.getWins(), data.getLosses(), data.getDraws(),
                    data.getWinRate(), formatDuration(data.getTotalSeconds()),
                    data.getGames() == 0 ? "—"
                            : data.lastResultText() + " · " + formatDuration(data.getLastSeconds()));
            UiComponents.showMessage(this, "战绩统计", text);
        } catch (IOException e) {
            UiComponents.showError(this, "战绩统计", e.getMessage());
        }
    }

    /** 一局终局时把结果记入当前账号战绩，靠 resultRecorded 保证只记一次。 */
    private void recordResult() {
        long seconds = gameStartMs == 0L ? 0L
                : (System.currentTimeMillis() - gameStartMs) / 1000L;
        gameStartMs = 0L;
        if (session.isGuest()) {
            return;
        }
        boolean localRed = lanConnected ? localIsRed : true; // 人机与单机均以红方为本地视角
        StatsRepository.Result result = switch (board.getResult()) {
            case DRAW -> StatsRepository.Result.DRAW;
            case RED_WIN -> localRed ? StatsRepository.Result.WIN : StatsRepository.Result.LOSS;
            case BLACK_WIN -> localRed ? StatsRepository.Result.LOSS : StatsRepository.Result.WIN;
            case ONGOING -> null;
        };
        if (result == null) {
            return;
        }
        try {
            stats.record(session, result, seconds);
            updateStatsMenu();
        } catch (IOException e) {
            hintLabel.setText("战绩写入失败：" + e.getMessage());
            hintLabel.setVisible(true);
        }
    }

    private static String formatDuration(long seconds) {
        long minutes = seconds / 60L;
        long rest = seconds % 60L;
        return minutes > 0 ? minutes + "分" + rest + "秒" : rest + "秒";
    }

    private void handleLogout() {
        String message = (lanConnected && lanSession != null)
                ? "当前处于局域网联机中，退出登录将断开联机并返回登录界面，确定要退出吗？"
                : "确定要退出当前账号并返回登录界面吗？";
        if (!UiComponents.showConfirm(this, "退出登录", message)) {
            return;
        }
        closePendingDialog();
        closeChatDialog();
        gameClock.stop();
        replayTimer.stop();
        exitReplay();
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
        historyList.addListSelectionListener(event -> {
            if (event.getValueIsAdjusting() || updatingHistory) {
                return;
            }
            int idx = historyList.getSelectedIndex();
            int total = board.getHistory().size();
            if (idx >= 0 && idx < total) {
                if (idx == total - 1) {
                    exitReplay();
                } else {
                    enterReplayStep(idx + 1);
                }
            }
        });

        historyScrollPane = new JScrollPane(historyList);
        historyScrollPane.setBorder(BorderFactory.createEmptyBorder());
        historyScrollPane.getViewport().setBackground(ViewStyle.SURFACE);
        card.add(historyScrollPane, BorderLayout.CENTER);

        JPanel replayBar = new JPanel(new GridLayout(1, 5, 4, 0));
        replayBar.setOpaque(false);
        replayStartBtn.addActionListener(e -> enterReplayStep(0));
        replayPrevBtn.addActionListener(e -> {
            int total = board.getHistory().size();
            if (total == 0) {
                return;
            }
            int current = replayMode ? replayStep : total;
            enterReplayStep(Math.max(0, current - 1));
        });
        replayPlayBtn.addActionListener(e -> toggleReplayPlay());
        replayNextBtn.addActionListener(e -> stepReplayForward());
        replayEndBtn.addActionListener(e -> exitReplay());
        replayBar.add(replayStartBtn);
        replayBar.add(replayPrevBtn);
        replayBar.add(replayPlayBtn);
        replayBar.add(replayNextBtn);
        replayBar.add(replayEndBtn);
        card.add(replayBar, BorderLayout.SOUTH);
        updateReplayButtons();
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
                gameStartMs = System.currentTimeMillis();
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
            UiComponents.showMessage(this, "提示", "请先关闭人机对战再进行联机。");
            return;
        }
        javax.swing.JTextField portField = new javax.swing.JTextField(String.valueOf(LanSession.DEFAULT_PORT), 10);
        JComboBox<String> sideBox = new JComboBox<>(new String[]{"执红（先手）", "执黑（后手）"});
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 8));
        panel.add(new JLabel("监听端口："));
        panel.add(portField);
        panel.add(new JLabel("我方执子："));
        panel.add(sideBox);

        if (!UiComponents.showCustomConfirm(this, "创建局域网房间", panel, "创建", "取消")) {
            return;
        }

        int port = parsePort(portField.getText());
        if (port < 0) {
            UiComponents.showError(this, "创建房间失败", "端口号必须是 1024~65535 之间的整数。");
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
            UiComponents.showError(this, "创建房间失败", "无法监听端口 " + port + "：" + ex.getMessage());
        }
    }

    private void joinLanRoom() {
        if (lanSession != null) {
            return;
        }
        if (aiEnabled || aiThinking) {
            UiComponents.showMessage(this, "提示", "请先关闭人机对战再进行联机。");
            return;
        }
        javax.swing.JTextField hostField = new javax.swing.JTextField("127.0.0.1", 14);
        javax.swing.JTextField portField = new javax.swing.JTextField(String.valueOf(LanSession.DEFAULT_PORT), 10);
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 8));
        panel.add(new JLabel("房主 IP："));
        panel.add(hostField);
        panel.add(new JLabel("端口："));
        panel.add(portField);

        if (!UiComponents.showCustomConfirm(this, "加入局域网房间", panel, "加入", "取消")) {
            return;
        }

        String host = hostField.getText().trim();
        if (host.isEmpty()) {
            UiComponents.showError(this, "加入房间失败", "请输入房主 IP 地址。");
            return;
        }
        int port = parsePort(portField.getText());
        if (port < 0) {
            UiComponents.showError(this, "加入房间失败", "端口号必须是 1024~65535 之间的整数。");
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
                    closeChatDialog();
                    chatLog.setLength(0);
                    exitReplay();
                    lanConnected = true;
                    localIsRed = isRed;
                    opponentName = opponent;
                    board.reset();
                    boardPanel.clearAnimations();
                    gameClock.reset();
                    gameStartMs = System.currentTimeMillis();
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
                        exitReplay();
                        boardPanel.animateMove(board.getLastMove());
                        boolean inCheck = !board.isGameOver() && board.isInCheck(board.isRedTurn());
                        SoundPlayer.playMove(board.getLastMove(), inCheck);
                        if (inCheck) {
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
                        UiComponents.showMessage(ChessFrame.this, "对局结束", "对手 " + opponentName + " 已认输。");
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
                        UiComponents.showMessage(ChessFrame.this, "和棋", "对手同意和棋。");
                    } else {
                        UiComponents.showMessage(ChessFrame.this, "提和结果", "对手拒绝了你的提和请求。");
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
                        gameStartMs = System.currentTimeMillis();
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
                        exitReplay();
                        board.reset();
                        boardPanel.clearAnimations();
                        gameClock.reset();
                        gameStartMs = System.currentTimeMillis();
                        controller.refreshGame();
                        UiComponents.showMessage(ChessFrame.this, "重开结果", "对手同意重开一局。");
                    } else {
                        UiComponents.showMessage(ChessFrame.this, "重开结果", "对手拒绝了重开请求。");
                    }
                });
            }

            @Override
            public void onUndoRequest() {
                SwingUtilities.invokeLater(() -> {
                    if (!lanConnected || lanSession == null || board.getHistory().isEmpty()) {
                        return;
                    }
                    boolean accept = confirm("对手 " + opponentName + " 请求悔棋，是否同意？");
                    lanSession.sendUndoResponse(accept);
                    if (accept) {
                        performLanUndo();
                    }
                });
            }

            @Override
            public void onUndoResponse(boolean accepted) {
                SwingUtilities.invokeLater(() -> {
                    if (!lanConnected) {
                        return;
                    }
                    if (accepted) {
                        performLanUndo();
                        UiComponents.showMessage(ChessFrame.this, "悔棋结果", "对手同意了你的悔棋请求。");
                    } else {
                        UiComponents.showMessage(ChessFrame.this, "悔棋结果", "对手拒绝了你的悔棋请求。");
                    }
                });
            }

            @Override
            public void onChatMessage(String text) {
                SwingUtilities.invokeLater(() -> {
                    if (!lanConnected) {
                        return;
                    }
                    appendChatLine(opponentName == null ? "对手" : opponentName, text);
                    if (chatDialog == null || !chatDialog.isVisible()) {
                        showChatDialog();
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
        closeChatDialog();
        chatLog.setLength(0);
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
            UiComponents.showMessage(this, "联机提示", reason + (wasConnected ? "，已切换回单机模式。" : ""));
        }
    }

    private void updateLanControls() {
        boolean active = lanSession != null;
        hostMenuItem.setEnabled(!active);
        joinMenuItem.setEnabled(!active);
        chatMenuItem.setEnabled(lanConnected);
        disconnectMenuItem.setEnabled(active);
        loadMenuItem.setEnabled(!session.isGuest() && !lanConnected && !aiThinking);
        importButton.setEnabled(!lanConnected && !aiThinking);
        aiButton.setEnabled(!active && !aiThinking);
        difficultyBox.setEnabled(!active && !aiThinking);
        undo.setEnabled(!aiThinking && !board.getHistory().isEmpty() && (!active || lanConnected));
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
        undo.setEnabled(!aiThinking && !board.getHistory().isEmpty() && (lanSession == null || lanConnected));

        // 同步右侧着法记录列表
        List<MoveRecord> history = board.getHistory();
        if (replayMode && replayStep >= history.size()) {
            exitReplay();
        }
        updatingHistory = true;
        try {
            historyModel.clear();
            for (int i = 0; i < history.size(); i++) {
                MoveRecord m = history.get(i);
                historyModel.addElement(String.format("%02d. %s %s", i + 1, m.getMovedPieceName(), m));
            }
            if (replayMode && replayStep > 0 && replayStep <= historyModel.getSize()) {
                historyList.setSelectedIndex(replayStep - 1);
                historyList.ensureIndexIsVisible(replayStep - 1);
            } else if (!historyModel.isEmpty()) {
                historyList.ensureIndexIsVisible(historyModel.getSize() - 1);
            }
        } finally {
            updatingHistory = false;
        }
        historyTitle.setText(replayMode
                ? String.format("着法记录 · 复盘 %d/%d", replayStep, history.size())
                : "着法记录");
        updateReplayButtons();

        if (board.isGameOver()) {
            gameClock.stop();
            if (!resultRecorded) {
                resultRecorded = true;
                recordResult();
            }
        } else {
            resultRecorded = false;
            if (gameStartMs == 0L) {
                gameStartMs = System.currentTimeMillis();
            }
            if (!gameClock.isUnlimited()) {
                gameClock.switchTurn(red);
            }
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
        UiComponents.showMessage(this, "对局结束", side(timedOutRed) + "单步超时判负！");
    }

    private void applyTheme() {
        contentPanel.setBackground(ViewStyle.BACKGROUND);
        menuBar.setBackground(ViewStyle.SURFACE);
        menuBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, ViewStyle.BORDER));
        gameMenu.setForeground(ViewStyle.TEXT);
        lanMenu.setForeground(ViewStyle.TEXT);
        timerMenu.setForeground(ViewStyle.TEXT);
        themeMenu.setForeground(ViewStyle.TEXT);
        soundMenu.setForeground(ViewStyle.TEXT);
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

    /** 撤销最后一步；单机人机模式下撤两步，联机模式下向对手发起悔棋协商。 */
    private void undoMove() {
        if (lanConnected && lanSession != null) {
            if (board.getHistory().isEmpty()) {
                return;
            }
            if (confirm("向对手 " + opponentName + " 发送悔棋请求？")) {
                lanSession.sendUndoRequest();
            }
            return;
        }
        if (lanSession != null) {
            UiComponents.showMessage(this, "提示", "尚未连接对手，暂时无法悔棋。");
            return;
        }
        if (aiThinking || board.getHistory().isEmpty()) {
            return;
        }
        exitReplay();
        board.undo();
        if (aiEnabled && !board.isRedTurn() && !board.getHistory().isEmpty()) {
            board.undo();
        }
        boardPanel.clearAnimations();
        controller.refreshGame();
    }

    private void performLanUndo() {
        if (board.getHistory().isEmpty()) {
            return;
        }
        exitReplay();
        board.undo();
        boardPanel.clearAnimations();
        controller.refreshGame();
    }

    // ---------- 局域网聊天 ----------

    private void showChatDialog() {
        if (chatDialog == null) {
            chatDialog = new JDialog(this, "联机聊天", false);
            chatDialog.setSize(340, 360);
            chatDialog.setLocationRelativeTo(this);

            RoundedPanel card = new RoundedPanel(new BorderLayout(0, 10), 12, false);
            card.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

            JLabel title = new JLabel("联机聊天");
            title.setFont(ViewStyle.uiFont(Font.BOLD, 14f));
            title.setForeground(ViewStyle.TEXT);
            card.add(title, BorderLayout.NORTH);

            chatArea = new javax.swing.JTextArea(chatLog.toString());
            chatArea.setEditable(false);
            chatArea.setLineWrap(true);
            chatArea.setWrapStyleWord(true);
            chatArea.setFont(ViewStyle.uiFont(Font.PLAIN, 13f));
            chatArea.setBackground(ViewStyle.SURFACE);
            chatArea.setForeground(ViewStyle.TEXT);
            JScrollPane scroll = new JScrollPane(chatArea);
            scroll.setBorder(BorderFactory.createLineBorder(ViewStyle.BORDER));
            card.add(scroll, BorderLayout.CENTER);

            javax.swing.JTextField input = new javax.swing.JTextField();
            input.setFont(ViewStyle.uiFont(Font.PLAIN, 13f));
            FlatButton sendBtn = new FlatButton("发送", Variant.PRIMARY);
            Runnable doSend = () -> {
                String text = input.getText().trim();
                if (text.isEmpty() || !lanConnected || lanSession == null) {
                    return;
                }
                lanSession.sendChat(text);
                appendChatLine("我", text);
                input.setText("");
            };
            input.addActionListener(e -> doSend.run());
            sendBtn.addActionListener(e -> doSend.run());

            JPanel bottom = new JPanel(new BorderLayout(6, 0));
            bottom.setOpaque(false);
            bottom.add(input, BorderLayout.CENTER);
            bottom.add(sendBtn, BorderLayout.EAST);
            card.add(bottom, BorderLayout.SOUTH);

            JPanel wrapper = new JPanel(new BorderLayout());
            wrapper.setBackground(ViewStyle.BACKGROUND);
            wrapper.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            wrapper.add(card, BorderLayout.CENTER);
            chatDialog.setContentPane(wrapper);
        }
        chatDialog.setVisible(true);
        chatDialog.toFront();
    }

    private void appendChatLine(String sender, String text) {
        String line = sender + "：" + text + "\n";
        chatLog.append(line);
        if (chatArea != null) {
            chatArea.append(line);
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        }
    }

    private void closeChatDialog() {
        if (chatDialog != null) {
            chatDialog.dispose();
            chatDialog = null;
            chatArea = null;
        }
    }

    // ---------- 复盘 / 逐步回放 ----------

    private FlatButton createReplayButton(String text, String tooltip) {
        FlatButton btn = new FlatButton(text, Variant.SECONDARY);
        btn.setFont(ViewStyle.uiFont(Font.BOLD, 11.5f));
        btn.setMargin(new java.awt.Insets(3, 2, 3, 2));
        btn.setToolTipText(tooltip);
        return btn;
    }

    private void enterReplayStep(int step) {
        List<MoveRecord> history = board.getHistory();
        if (history.isEmpty()) {
            exitReplay();
            return;
        }
        int prevStep = replayMode ? replayStep : history.size();
        int clamped = Math.max(0, Math.min(step, history.size()));
        if (clamped == history.size()) {
            exitReplay();
            if (clamped == prevStep + 1 && !history.isEmpty()) {
                boolean inCheck = !board.isGameOver() && board.isInCheck(board.isRedTurn());
                boardPanel.animateMove(history.get(clamped - 1));
                SoundPlayer.playMove(history.get(clamped - 1), inCheck);
                if (inCheck) {
                    boardPanel.showCheckBanner();
                }
            }
            return;
        }
        Board replayBoard = new Board();
        for (int i = 0; i < clamped; i++) {
            MoveRecord m = history.get(i);
            replayBoard.tryMove(m.getFromRow(), m.getFromCol(), m.getToRow(), m.getToCol());
        }
        replayMode = true;
        replayStep = clamped;
        controller.setReplayMode(true);
        boardPanel.setDisplayBoard(replayBoard);
        if (clamped == prevStep + 1 && clamped > 0) {
            boolean inCheck = !replayBoard.isGameOver() && replayBoard.isInCheck(replayBoard.isRedTurn());
            boardPanel.animateMove(history.get(clamped - 1));
            SoundPlayer.playMove(history.get(clamped - 1), inCheck);
            if (inCheck) {
                boardPanel.showCheckBanner();
            }
        } else if (clamped == prevStep - 1 && prevStep > 0) {
            boardPanel.animateMoveReverse(history.get(prevStep - 1));
        }
        updatingHistory = true;
        try {
            if (clamped > 0) {
                historyList.setSelectedIndex(clamped - 1);
                historyList.ensureIndexIsVisible(clamped - 1);
            } else {
                historyList.clearSelection();
            }
        } finally {
            updatingHistory = false;
        }
        historyTitle.setText(String.format("着法记录 · 复盘 %d/%d", replayStep, history.size()));
        syncReplayStatus(replayBoard, replayStep, history.size());
        updateReplayButtons();
    }

    private void syncReplayStatus(Board replayBoard, int step, int total) {
        boolean red = replayBoard.isRedTurn();
        boolean inCheck = !replayBoard.isGameOver() && replayBoard.isInCheck(red);
        modeBadge.setText(String.format("复盘回放 · %d/%d", step, total));
        modeBadge.setBadgeStyle(ViewStyle.ACCENT_SOFT, ViewStyle.ACCENT);
        status.setText(switch (replayBoard.getResult()) {
            case ONGOING -> side(red) + "走棋" + (inCheck ? " · 被将军" : "");
            case RED_WIN -> "红方胜 · " + replayBoard.getResultReason();
            case BLACK_WIN -> "黑方胜 · " + replayBoard.getResultReason();
            case DRAW -> "和棋 · " + replayBoard.getResultReason();
        });
        status.setForeground(inCheck || replayBoard.getResult() == Board.GameResult.RED_WIN
                ? ViewStyle.RED_PIECE : ViewStyle.TEXT);
        sideDot.setSide(red, replayBoard.getResult());
        var move = replayBoard.getLastMove();
        lastMove.setText(move == null ? "上一步：开局" : "上一步：" + move.getMovedPieceName() + " " + move);
    }

    private void stepReplayForward() {
        List<MoveRecord> history = board.getHistory();
        int total = history.size();
        if (total == 0) {
            exitReplay();
            return;
        }
        if (!replayMode) {
            enterReplayStep(0);
            return;
        }
        if (replayStep + 1 >= total) {
            enterReplayStep(total);
        } else {
            enterReplayStep(replayStep + 1);
        }
    }

    private void toggleReplayPlay() {
        if (board.getHistory().isEmpty()) {
            return;
        }
        if (replayTimer.isRunning()) {
            replayTimer.stop();
        } else {
            if (!replayMode) {
                enterReplayStep(0);
            }
            replayTimer.start();
        }
        updateReplayButtons();
    }

    private void exitReplay() {
        replayTimer.stop();
        if (!replayMode) {
            updateReplayButtons();
            return;
        }
        replayMode = false;
        replayStep = 0;
        controller.setReplayMode(false);
        boardPanel.setDisplayBoard(null);
        updatingHistory = true;
        try {
            historyList.clearSelection();
            if (!historyModel.isEmpty()) {
                historyList.ensureIndexIsVisible(historyModel.getSize() - 1);
            }
        } finally {
            updatingHistory = false;
        }
        historyTitle.setText("着法记录");
        refreshStatus();
        updateReplayButtons();
    }

    private void updateReplayButtons() {
        int total = board.getHistory().size();
        boolean hasHistory = total > 0;
        replayStartBtn.setEnabled(hasHistory && (!replayMode || replayStep > 0));
        replayPrevBtn.setEnabled(hasHistory && (!replayMode || replayStep > 0));
        replayPlayBtn.setEnabled(hasHistory);
        replayPlayBtn.setText(replayTimer.isRunning() ? "停" : "播");
        replayNextBtn.setEnabled(hasHistory && replayMode);
        replayEndBtn.setEnabled(replayMode);
    }

    // ---------- 人机对战 ----------

    private void toggleAi() {
        if (lanConnected || lanSession != null) {
            UiComponents.showMessage(this, "提示", "联机中不能开启人机对战。");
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
                        boolean inCheck = !board.isGameOver() && board.isInCheck(board.isRedTurn());
                        SoundPlayer.playMove(board.getLastMove(), inCheck);
                        if (inCheck) {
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
        return UiComponents.showConfirm(this, "确认", message);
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
                gameStartMs = System.currentTimeMillis();
            }
            controller.refreshGame();
            if (result.isSuccess()) {
                UiComponents.showMessage(this, "导入成功", result.getMessage());
            } else {
                UiComponents.showError(this, "导入失败", result.getMessage());
            }
            if (result.isSuccess()) {
                maybeAiMove();
            }
        } catch (Exception ex) {
            UiComponents.showError(this, "导入失败", "读取棋谱失败：" + ex.getMessage());
        }
    }

    private void showError(IOException error) {
        UiComponents.showError(this, "存读档", error.getMessage());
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
