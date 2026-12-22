# XiangQi-Merged

Java 21 + Swing 中国象棋项目，无第三方依赖。运行入口为 `edu.sustech.xiangqi.Main`。

## 模块结构

代码位于 `src/main/java/edu/sustech/xiangqi/`：

- `account/`：`AccountService`（注册、登录、游客会话，密码使用随机盐 `PBKDF2WithHmacSHA256` 哈希存储，兼容旧明文）
- `model/`：`Board`、`Piece` 及七类棋子类、`MoveRecord`、`GameSnapshot`、`ChessManual`、`AiPlayer`
- `controller/`：`ChessController`（鼠标选子/落子、回合与模式权限控制、回调通知）
- `network/`：`LanMessage`、`LanSession`、`LanListener`（TCP 局域网联机与聊天）
- `persistence/`：`LocalFiles`、`SaveRepository`、`StatsRepository`
- `view/`：`LoginFrame`、`LoginPanel`、`ChessFrame`、`BoardPanel`、`GameClock`、`SoundPlayer`、`UiComponents`、`ViewStyle`

## 主要功能

### 账号与存读档

- 启动后进入 `LoginFrame`，支持注册、登录和游客模式。
- 账号文件保存在 `~/.xiangqi/accounts-plaintext.properties`（文件名沿用旧名，密码已改为 `pbkdf2:<iterations>:<salt>:<hash>` 格式），写入时通过 `accounts.lock` 文件锁和 `LocalFiles.write()` 保证原子性。
- 存档保存在 `~/.xiangqi/saves/<sha256>.txt`，游客不可存读档；读档时通过 `Board.restore()` 从开局重放历史校验，失败时保留原对局。
- 联机或 AI 思考期间禁用读档。

### 对局与棋规

- `Board.tryMove()` 负责回合校验、己方/将帅目标检查、局部走法（`Piece.canMove()`）、送将与将帅照面检查、将军与将死/困毙判定。
- 走棋失败原因保存在 `Board.getLastMoveError()`，成功落子或 `reset()` 后清空；`ChessController` 通过 `onMoveFailed` 回调通知界面显示。
- `Board.undo()` 根据 `MoveRecord` 中保存的 `movedPiece` 与 `capturedPiece` 撤销最后一步。人机对战下一次撤销两步（电脑应手和玩家落子）；联机模式下改为发送 `UNDO_REQ` 经双方确认后执行。
- 复盘时 `ChessFrame` 生成对应步数的临时 `Board` 并调用 `BoardPanel.setDisplayBoard()`，同时通过 `ChessController.setReplayMode(true)` 屏蔽棋盘点击。

### 棋谱导入

入口：`ChessManual.importTo(Board board, String text)`，返回 `ImportResult`。界面入口为底部「导入棋谱」按钮。

支持格式：
- 中文记谱：`炮二平五`、`马8进7`、`前炮进四`
- ICCS 风格坐标：`h7e7`、`h2-e2`（列 `a`~`i` 对应 0~8，行 `0`~`9` 对应 `Board` 行号）
- 内部坐标：`7,7-7,4`、`(7,7)->(7,4)`
- 存档文本：`GameSnapshot.toText()` 输出格式

支持忽略回合序号（`1.`）、结果标记（`1-0` / `0-1` / `*`）、注释（`#`、`//`、`;`、`{...}`）、PGN 头信息行和 UTF-8 BOM。文件按 UTF-8 读取，含替换字符时改用 GBK 重读。

示例文件：`manual/example-chinese.txt`、`manual/example-iccs.txt`。

导入时在临时 `Board` 上逐一调用 `tryMove()` 校验，全部合法后通过 `board.restore()` 一次性替换当前局面；任意一步失败则原局面不变，并返回出错步数与原因。

### 人机对战

入口：`AiPlayer.chooseMove(Board board, boolean aiRed, Difficulty difficulty)`。计算在后台线程 `xiangqi-ai` 中执行，通过 `SwingUtilities.invokeLater()` 回到 EDT 落子。

| 难度 | 搜索层数 | 随机扰动 |
| --- | --- | --- |
| 简单 (`EASY`) | 1 | 0~399 |
| 普通 (`NORMAL`) | 2 | 0~4 |
| 困难 (`HARD`) | 3 | 0 |

估值使用 `AiPlayer.material(Board, boolean)`：将帅 10000、车 900、炮 450、马 400、士象 200、兵卒 100，过河兵卒 +60，终局 ±100000。搜索采用 negamax，每次在 `board.copyForSearch()` 副本上进行，不修改真实棋盘。界面上的子力差显示复用同一 `material()` 方法，仅在人机模式下展示。

人机与联机互斥。

### 局域网联机与聊天

默认端口 `18888`，使用 UTF-8 单行文本协议（`LanMessage`）：

- 握手与对局：`HELLO`、`START`、`MOVE`、`RESIGN`、`BYE`
- 协商：`DRAW_OFFER` / `DRAW_ACCEPT` / `DRAW_REJECT`、`RESTART_REQ` / `RESTART_OK` / `RESTART_NO`、`UNDO_REQ` / `UNDO_OK` / `UNDO_NO`
- 聊天：`CHAT`

`LanSession` 开启了 `TCP_NODELAY` 和 `SO_KEEPALIVE`；`getLocalLanAddresses()` 会过滤回环和常见虚拟网卡（vmware、virtualbox、vbox、hyper-v、vethernet、wsl、docker、tailscale、zerotier、tap、tun、vpn）。网络回调在 `ChessFrame` 中通过 `SwingUtilities.invokeLater()` 切回 EDT。

### 行棋音效

`SoundPlayer` 使用 `javax.sound.sampled` 现场合成 44.1kHz、16 位单声道 PCM，无需外部音频文件：

- `MOVE`：120ms，235Hz 木质敲击加轻微回弹
- `CAPTURE`：220ms，190Hz 首击加 58ms 后 275Hz 第二击
- `CHECK`：200ms，落子声叠加 1180Hz/1770Hz 短促提示音

播放优先级为吃子 > 将军 > 落子，在守护线程 `xiangqi-sound` 中执行，无音频设备时静默忽略。菜单栏「音效」可开关。

### 战绩统计

`StatsRepository` 按用户名 SHA-256 哈希保存于 `~/.xiangqi/stats/<sha256>.txt`，记录胜、负、和、累计对局时长和最近一局结果。游客不记录。

统计在 `ChessFrame.refreshStatus()` 中通过 `resultRecorded` 标记控制每局只记录一次。口径：联机按本地方，人机与单机按红方。
