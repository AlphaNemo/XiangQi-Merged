# 成员 B 答辩指南：负责功能的代码实现详解

> 本文档面向 **成员 B** 的课程项目答辩，依据 [`Doc/基本任务分工.md`](Doc/基本任务分工.md) 与最新代码提交（含统一弹出式对话框、棋子滑行动画、对战聊天、走棋回放、TCP Keep-Alive 与虚拟网卡过滤等），结合 `src/main/java/edu/sustech/xiangqi/` 下的真实源码，逐项阐明每个功能的**代码位置、核心类与方法、调用链路、关键实现细节及并发/边界处理**。
>
> **答辩分工协调说明**：与 [`答辩讲稿-个人负责模块.md`](答辩讲稿-个人负责模块.md)（成员 A）已对齐并消除冲突——**行棋音效（`SoundPlayer.java`）**与**战绩统计（`StatsRepository.java`）**由成员 A 主讲；成员 B 在走棋/回放/联机落点处说明对音效接口的调用配合即可。双方总答辩时长平均分配为 **各约 6 分钟（总计 12 分钟）**。

---

## 零、团队答辩平均分配总表（冲突协调后）

| 成员 | 答辩时长 | 主讲模块（无重叠） | 核心文件 / 演示重点 |
| :--- | :---: | :--- | :--- |
| **成员 A** | **约 6 分钟** | 1. 棋谱导入（原子校验与恢复）<br>2. 人机对战与三档难度<br>3. 悔棋（人机撤两步 / 联机协商）<br>4. 子力差与走棋失败原因提示<br>5. 行棋音效（`SoundPlayer.java`）<br>6. 战绩统计（`StatsRepository.java`） | `ChessManual.java`、`AiPlayer.java`、`Board.undo()`、`SoundPlayer.java`、`StatsRepository.java` |
| **成员 B** | **约 6 分钟** | 1. 基础任务 1–5 的界面、登录与交互<br>2. 存读档菜单与状态彻底同步<br>3. 局域网联机对战（协议/Keep-Alive/过滤虚拟网卡/断连原因）<br>4. 对战实时聊天（`CHAT` 协议与非阻塞窗口）<br>5. UI 重构美化与统一模态对话框<br>6. 棋子滑行动画与走棋回放（复盘） | `Main.java`、`LoginPanel.java`、`ChessFrame.java`、`BoardPanel.java`、`ChessController.java`、`Lan*.java`、`ViewStyle.java`、`UiComponents.java` |

> 注：账号持久化文件 `~/.xiangqi/accounts-plaintext.properties` 虽保留旧文件名，但内部密码已改为**随机盐 + `PBKDF2WithHmacSHA256` 哈希**存储（`AccountService.java` L23, L49, L66–70）。

---

## 一、整体架构与成员 B 核心文件清单

项目采用 **MVC 分层 + 独立网络通信层** 的架构：
- **Model（模型层）**：`Board`、`Piece` 子类、`MoveRecord`、`GameSnapshot`、`AiPlayer` 等，维护棋盘状态、合法性校验、终局判定与 AI 搜索。
- **View（视图层）**：`LoginFrame`、`LoginPanel`、`ChessFrame`、`BoardPanel`、`ViewStyle`、`UiComponents`、`SoundPlayer`、`GameClock`（成员 B 核心负责），负责界面布局、自定义绘制、动画与音效、统一弹窗、状态展示与用户输入入口。
- **Controller（控制层）**：`ChessController`（成员 B 核心负责），连接 `BoardPanel` 的鼠标事件与 `Board` 的走棋逻辑，承担单机/联机/人机/回放模式的输入权限路由。
- **Network（网络层）**：`LanMessage`、`LanSession`、`LanListener`（成员 B 扩展功能核心），基于 TCP Socket 实现局域网点对点联机、聊天与断线检测。

### 成员 B 负责的核心文件一览

| 模块 | 相对路径（`src/main/java/edu/sustech/xiangqi/`） | 核心职责 |
| :--- | :--- | :--- |
| 程序入口 | `Main.java` | 开启抗锯齿、初始化服务并在 EDT 启动 `LoginFrame` |
| 登录与注册 | `view/LoginFrame.java`、`view/LoginPanel.java` | 登录/注册/游客入口、表单校验、印章徽标绘制 |
| 主窗口与菜单 | `view/ChessFrame.java` | 布局整合、存读档菜单、状态栏、历史着法、回放控制、联机聊天、音效开关、统一弹窗调度 |
| 棋盘视图 | `view/BoardPanel.java` | 水墨风棋盘与棋子绘制、坐标换算、选中高亮、合法落点提示、棋盘翻转、棋子滑行动画与回放棋盘切换 |
| 棋盘控制器 | `controller/ChessController.java` | 鼠标点击选子/切子/落子、回合/阵营/回放权限过滤、动画与音效接口调用、状态刷新回调 |
| 局域网联机 | `network/LanMessage.java`、`LanSession.java`、`LanListener.java` | 文本协议编解码（含 `CHAT`）、TCP 建房/加入、Keep-Alive、虚拟网卡过滤、后台读线程与断连原因暴露 |
| 视觉规范与控件 | `view/ViewStyle.java`、`view/UiComponents.java` | 统一水墨色板与字体工具、`RoundedPanel` / `FlatButton` / `StyledTextField` 及统一模态对话框（`showMessage` / `showConfirm` / `showDialog`） |
| 协同模块（A 主讲） | `view/SoundPlayer.java` | 干燥木质棋子拍击音效合成与后台播放；成员 B 负责在走棋交互、联机落点与回放前进处配合调用 |

---

## 二、基础任务 1：对局重开入口与状态重置联动

- **分工位置**：`view/ChessFrame.java`、`controller/ChessController.java`（L65–67）、`view/BoardPanel.java`

### 1. 实现逻辑与调用链路
在 `ChessFrame` 中点击“重开一局”按钮后，根据当前是否处于局域网联机状态执行不同分支：
- **单机 / 人机模式**：
  1. `board.reset()`：恢复标准开局、清空历史着法与终局状态（Model）。
  2. `boardPanel.clearAnimations()`：清除棋盘上可能正在播放的滑行动画。
  3. `gameClock.reset()`：重置对局计时器。
  4. `controller.refreshGame()`：清除控制器中记录的 `selectedRow / selectedCol` 选中状态（调用 `BoardPanel.showSelection(-1, -1)` 触发重绘），并通过回调 `refreshStatus.run()` 触发 `ChessFrame.refreshStatus()`（`ChessFrame.java` L872）。
- **局域网联机模式**：
  - 通过 `UiComponents.showConfirm(...)` 弹出统一风格的确认框，确认后调用 `lanSession.sendRestartRequest()` 发送 `RESTART_REQ`，等待对方确认后再双方同步重置。

### 2. 关键细节
- **为什么调用 `controller.refreshGame()` 而不是仅仅 `repaint()`**？
  - `ChessController.refreshGame()` 不仅清除上一局遗留的棋子选中高亮框，还通过构造函数注入的 `this::refreshStatus`（`ChessFrame.java` L145）回调通知 `ChessFrame.refreshStatus()`（L872），一次性重置红方先手提示、清空上一步着法、清空右侧历史着法列表并重新启用认输/和棋按钮，实现了 Controller 与 Frame 的解耦。

---

## 三、基础任务 2：多用户登录、注册与游客入口

- **分工位置**：`Main.java`、`view/LoginFrame.java`、`view/LoginPanel.java`

### 1. 启动与会话传递流程
1. **程序入口（`Main.java`）**：
   - 在 `SwingUtilities.invokeLater` 中执行，保证界面创建位于 Swing 事件派发线程（EDT）。
   - 创建 `AccountService` 与 `SaveRepository`，打开 `LoginFrame`，并在回调 Lambda 中接收登录成功的 `UserSession`，随后创建并显示 `ChessFrame`。
2. **登录面板（`LoginPanel.java`）**：
   - 支持**登录 / 注册双模式切换**以及**游客登录**。
   - 登录或注册成功后，关闭 `LoginFrame`（`dispose()`）并触发回调进入主棋盘窗口。

---

## 四、基础任务 3 & 4：棋盘绘制、走棋交互与存读档联动

### 1. 棋盘绘制与走棋交互
- **分工位置**：`view/BoardPanel.java`、`controller/ChessController.java`
- **实现逻辑**：
  1. `BoardPanel` 负责绘制水墨风棋盘网格、楚河汉界、棋子、选中高亮框、合法走法提示点以及上一步着法的直角标记；同时支持 `setFlipped(boolean)` 翻转视角（局域网黑方使用）。
  2. `ChessController` 监听鼠标点击，将像素坐标换算为棋盘行列 `(row, col)`：
     - **权限过滤**（`ChessController.java` L90）：若处于**回放模式（`replayMode`）**或**终局状态（`board.isGameOver()`）**，直接拦截点击；联机或人机模式下，非己方回合同样拦截。
     - **选子 / 切子 / 落子**：选中己方棋子后高亮合法落点；点击合法目标格完成走子后，调用 `boardPanel.animateMove(board.getLastMove())`（L124）播放滑行动画，并调用 `SoundPlayer.playMove(board.getLastMove(), inCheck)`（L126）播放对应音效，最后触发 `refreshStatus`。

### 2. 存读档与状态同步
- **分工位置**：`view/ChessFrame.java`（L186–200, L733）
- **实现逻辑**：
  1. **权限控制**：游客账号禁用读档（`loadMenuItem.setEnabled(!session.isGuest())`，L187）；在局域网联机（`lanConnected`）或 AI 思考（`aiThinking`）期间动态禁用读档（L733），防止打断网络同步或异步 AI 计算。
  2. **读档执行链路（L188–198）**：
     - `saves.load(session, board)`：从本地存档恢复棋盘状态。
     - `boardPanel.clearAnimations()`：清理读档前残留的移动动画。
     - `gameClock.reset()`：重置计时器。
     - `controller.refreshGame()`：清除选中框并回调 `ChessFrame.refreshStatus()`，同步当前执棋方、历史着法列表和按钮状态。
     - `maybeAiMove()`：若当前为人机模式且读档后轮到 AI 走棋，自动触发 AI 落子。
  3. **异常处理**：外层包裹 `try-catch (IOException e)`，读取失败时调用 `showError(e)` 弹出统一风格的错误提示框。

---

## 五、扩展功能 1：局域网对战（含聊天与网络健壮性增强）

- **分工位置**：`network/LanMessage.java`、`network/LanSession.java`、`network/LanListener.java`、`view/ChessFrame.java`

### 1. TCP 建房/加入与网络健壮性（`LanSession.java`）
- **虚拟网卡过滤（L84）**：在 `getLocalLanAddresses()` 枚举本机局域网 IP 时，过滤掉 `virtualbox` 等虚拟网卡地址，避免玩家建房时看到不可达的虚拟 IP。
- **开启 TCP Keep-Alive（L159）**：在 Socket 建立连接后调用 `s.setKeepAlive(true)`，配合底层心跳及时感知异常断线（如对方直接拔网线或进程崩溃）。
- **暴露底层断连原因**：后台读线程捕获异常或连接关闭时，将具体的断连原因传递给 `LanListener`，方便界面给出明确的断线提示。

### 2. 自定义文本协议与聊天功能（`LanMessage.java`、`ChessFrame.java`）
- **协议格式**：采用空格分隔的 UTF-8 单行文本协议，覆盖 `HELLO`、`START`、`MOVE`、`RESIGN`、`DRAW_*`、`RESTART_*`、`BYE` 以及新增的 **`CHAT`**（`LanMessage.java` L21, L76, L122）。
- **联机聊天实现**：
  - `LanSession` 收到 `CHAT` 消息后，通过 `listener.onChatMessage(msg.getText())`（`LanSession.java` L184）回调给 `ChessFrame`。
  - `ChessFrame` 中通过 `chatMenuItem`（“联机聊天”，L229–239）打开非阻塞的聊天窗口 `showChatDialog()`（L1059），支持实时收发消息并记录在 `chatLog` 中；联机断开或重开时通过 `closeChatDialog()`（L178, L316）自动清理。
- **EDT 线程安全**：`ChessFrame.createLanListener()` 将所有 `LanListener` 回调包裹在 `SwingUtilities.invokeLater(...)` 中，确保后台网络线程的事件安全切换回 Swing EDT 再更新界面。

---

## 六、扩展功能 2：UI 重构美化、动画、回放与音效

### 1. 视觉规范与统一弹出式对话框（`ViewStyle.java`、`UiComponents.java`）
- **水墨风规范（`ViewStyle.java`）**：集中管理水墨色板与 `pickFont` 跨平台字体回退。
- **自绘组件与统一弹窗（`UiComponents.java`）**：
  - 封装了 `RoundedPanel`、`FlatButton`（4 种变体）、`StyledTextField`、`StyledPasswordField`、`StatusBadge`。
  - 新增统一模态对话框工具方法：`showMessage`（L276）、`showError`（L280）、`showConfirm`（L284）及底层 `showDialog`（L307–313），替代了 Swing 原生粗糙的 `JOptionPane` 弹窗，使所有提示、确认与报错弹窗都保持一致的水墨圆角风格。

### 2. 棋子滑行动画（`BoardPanel.java`）
- **实现位置**：`BoardPanel.java` L53–193
- **运行逻辑**：
  - 使用 `javax.swing.Timer`（`animTimer`，L74）驱动逐帧重绘。
  - 走棋时调用 `animateMove(MoveRecord)`（L115）或悔棋/回放后退时调用 `animateMoveReverse(MoveRecord)`（L132），记录起始格 `(animFromRow, animFromCol)`、目标格 `(animToRow, animToCol)` 与开始时间戳 `animMoveStartNs = System.nanoTime()`（L154）。
  - 在绘制时根据已流逝时间计算插值进度（带缓动效果），让棋子从起点平滑滑行到终点，并在吃子时配合涟漪效果，解决了早期版本棋子瞬移或滑行生硬的问题。

### 3. 走棋回放（复盘）功能（`ChessFrame.java`、`BoardPanel.java`、`ChessController.java`）
- **实现位置**：
  - `ChessFrame.java`：回放控制按钮 `|<`、`<`、`播`、`>`、`>|`（L109–113, L420–432）、`replayTimer`（1400ms 自动播放，L114, L143）、`enterReplayStep(int step)`（L1142）。
  - `BoardPanel.java`：`setDisplayBoard(Board replayBoard)`（L97–106）。
  - `ChessController.java`：`setReplayMode(boolean)`（L65–67）。
- **运行逻辑**：
  1. 点击右侧历史着法列表中的某一步或底部的回放控制按钮，触发 `enterReplayStep(step)`。
  2. `ChessFrame` 根据历史记录重演生成对应步数的临时 `Board` 快照，并通过 `boardPanel.setDisplayBoard(replayBoard)` 切换棋盘视图的显示数据源，同时调用 `controller.setReplayMode(true)` 锁定真实棋盘的走棋操作。
  3. 点击“播”可启动 `replayTimer` 自动逐步前进；点击 `>|` 退出复盘模式，恢复真实棋盘显示与交互。

### 4. 行棋音效联动说明（主讲归成员 A）
- **分工协调**：行棋音效（`view/SoundPlayer.java`）的 PCM 合成原理、优先级（`CAPTURE > CHECK > MOVE`）与后台线程播放由**成员 A** 主讲（见 [`答辩讲稿-个人负责模块.md`](答辩讲稿-个人负责模块.md) 第 6 节）。
- **成员 B 配合接入点**：
  - `ChessController.java` L126：本地成功落子后调用 `SoundPlayer.playMove(board.getLastMove(), inCheck)`。
  - `ChessFrame.java` L100, L276–281：在菜单栏提供“音效”复选框（`soundItem`）开关 `SoundPlayer.setEnabled(...)`。

---

## 七、答辩高频问题速查

1. **为什么网络回调和音效播放都要考虑线程问题？**
   - Swing 的所有 UI 更新必须在事件派发线程（EDT）中执行，因此 `LanSession` 的后台读线程收到消息后，必须通过 `SwingUtilities.invokeLater` 切回 EDT 再更新 `ChessFrame`；而 `SourceDataLine` 播放音频是阻塞 I/O，因此 `SoundPlayer.play()` 必须放到后台守护线程中执行，避免卡顿界面。
2. **走棋回放时如何保证不会误操作真实棋盘？**
   - 进入回放模式时，一方面通过 `BoardPanel.setDisplayBoard(replayBoard)` 让视图层展示回放快照而不改动真实 `Board`；另一方面调用 `ChessController.setReplayMode(true)`，在 `handleClick` 入口处直接拦截所有棋盘点击事件。
3. **局域网联机做了哪些稳定性优化？**
   - 在 `LanSession` 中开启了 `Socket.setKeepAlive(true)`、过滤了 `virtualbox` 等虚拟网卡地址，并在读线程异常断开时把底层断连原因暴露给界面提示用户。
