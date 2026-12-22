# 成员 B 功能代码实现说明

下文路径相对于 `src/main/java/edu/sustech/xiangqi/`。

## 负责模块与文件

| 模块 | 文件 | 职责 |
| --- | --- | --- |
| 入口 | `Main.java` | 开启抗锯齿，在 EDT 初始化 `AccountService`、`SaveRepository`、`StatsRepository` 并打开 `LoginFrame` |
| 登录 | `view/LoginFrame.java`、`view/LoginPanel.java` | 登录/注册切换与游客入口 |
| 主窗口 | `view/ChessFrame.java` | 布局、存读档菜单、状态栏、历史列表、回放控制、联机聊天、音效开关 |
| 棋盘视图 | `view/BoardPanel.java` | 棋盘与棋子绘制、坐标换算、选中高亮、合法落点提示、棋盘翻转、滑行动画、回放棋盘切换 |
| 控制器 | `controller/ChessController.java` | 鼠标点击处理、回合/模式/回放权限过滤、动画与音效调用、状态刷新回调 |
| 局域网联机 | `network/LanMessage.java`、`network/LanSession.java`、`network/LanListener.java` | 文本协议编解码、TCP 建房/加入、Keep-Alive、虚拟网卡过滤、消息读取与断连通知 |
| 界面组件 | `view/ViewStyle.java`、`view/UiComponents.java` | 配色与字体、`RoundedPanel`/`FlatButton`/`StyledTextField`、统一模态对话框（`showMessage`/`showError`/`showConfirm`/`showDialog`） |

## 1. 重开一局与状态同步

点击「重开一局」时：
- 单机/人机模式：依次调用 `board.reset()`、`boardPanel.clearAnimations()`、`gameClock.reset()`、`controller.refreshGame()`。
- 联机模式：通过 `UiComponents.showConfirm()` 确认后调用 `lanSession.sendRestartRequest()`，对方同意后双方同步重置。

`ChessController.refreshGame()` 会清除 `selectedRow`/`selectedCol` 并调用构造时传入的 `refreshStatus` 回调（`ChessFrame::refreshStatus`），统一刷新回合提示、上一步、历史列表和按钮状态。

## 2. 登录与会话传递

`Main.main()` 在 `SwingUtilities.invokeLater()` 中创建服务实例并显示 `LoginFrame`。登录、注册或选择游客后，通过回调传入 `AccountService.Session`，关闭登录窗口并创建 `ChessFrame`。

## 3. 棋盘交互与存读档

`ChessController.handleClick()` 的处理顺序：
1. 若处于 `replayMode` 或 `board.isGameOver()`，直接返回。
2. 联机或人机模式下，非己方回合直接返回。
3. 再次点击已选子取消选中；点击其他己方棋子切换选中。
4. 调用 `board.tryMove()`；成功后触发 `boardPanel.animateMove()`、`SoundPlayer.playMove()`、`refreshGame()`，并在必要时触发 `onLocalMove` 或 `afterMove`。失败时触发 `onMoveFailed`。

存读档限制：游客禁用读档；联机或 AI 思考期间禁用读档。读档成功后依次清理动画、重置计时器、调用 `controller.refreshGame()`，人机模式下若轮到 AI 则触发 `maybeAiMove()`。

## 4. 局域网联机与聊天

- 协议（`LanMessage`）：UTF-8 单行文本、空格分隔，包含 `HELLO`、`START`、`MOVE`、`RESIGN`、`DRAW_*`、`RESTART_*`、`UNDO_*`、`CHAT`、`BYE`。
- `LanSession`：
  - `getLocalLanAddresses()` 过滤回环接口和 `vmware`、`virtualbox`、`vbox`、`hyper-v`、`vethernet`、`wsl`、`docker`、`tailscale`、`zerotier`、`tap`、`tun`、`vpn` 等虚拟网卡。
  - `attachSocket()` 设置 `setTcpNoDelay(true)` 和 `setKeepAlive(true)`。
  - `readLoop()` 在后台线程读取消息，异常断开时把异常类型与信息传给 `listener.onDisconnected()`。
- `ChessFrame` 中所有 `LanListener` 回调都包在 `SwingUtilities.invokeLater()` 中执行。
- 聊天通过 `CHAT` 消息收发，界面使用非阻塞窗口 `showChatDialog()`，断线或重开时调用 `closeChatDialog()` 关闭。

## 5. 动画、回放与弹窗

- 滑行动画：`BoardPanel` 使用 `javax.swing.Timer` 驱动重绘，根据 `System.nanoTime()` 计算插值进度，支持正向（`animateMove`）与反向（`animateMoveReverse`）动画。
- 复盘回放：`ChessFrame` 提供 `|<`、`<`、`播`、`>`、`>|` 按钮和 `1400ms` 的 `replayTimer`。进入某一步时生成对应步数的临时 `Board`，交给 `boardPanel.setDisplayBoard()` 显示，并调用 `controller.setReplayMode(true)` 屏蔽操作。
- 统一弹窗：`UiComponents` 封装 `showMessage`、`showError`、`showConfirm`、`showDialog`，替代原生 `JOptionPane`。

## 6. 音效接入点

音效实现（`view/SoundPlayer.java`）由成员 A 负责。成员 B 侧的接入位置：
- `ChessController.java`：本地落子成功后调用 `SoundPlayer.playMove(board.getLastMove(), inCheck)`。
- `ChessFrame.java`：菜单栏音效开关绑定 `SoundPlayer.setEnabled(...)`。
