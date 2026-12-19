# 成员 B 答辩口述稿（协调后 · 约 6 分钟）

> 与 [`答辩讲稿-个人负责模块.md`](答辩讲稿-个人负责模块.md)（成员 A，约 6 分钟）对齐，总计约 12 分钟，职责边界无重叠。
> **分工说明**：**行棋音效（`SoundPlayer.java`）** 与 **战绩统计（`StatsRepository.java`）** 由成员 A 主讲，成员 B 仅说明界面开关与落点调用配合。

---

## 0. 开场（约 20 秒）

各位老师好，我是成员 B。在本次中国象棋项目中，我主要负责**基本任务的界面与交互控制**，以及**局域网联机对战（含聊天与断线检测）**、**UI 重构与统一弹窗**、**棋子滑行动画**和**走棋回放（复盘）**等功能。

## 1. 基础任务：界面、登录与交互控制（约 1 分 30 秒）

1. **登录与入口**：程序从 `Main` 启动后，在 Swing EDT 上初始化账号与存档服务，弹出 `LoginFrame`，支持登录、注册双模式切换以及游客登录；验证通过后通过回调关闭登录框并进入主界面 `ChessFrame`。
2. **棋盘绘制与走棋交互**：
   - `BoardPanel` 负责绘制水墨风棋盘、棋子、选中框、合法落点提示以及上一步着法的直角标记，并支持视角翻转。
   - `ChessController` 处理鼠标点击，将像素坐标换算为棋盘行列，完成“选子—提示—落子”的流程；通过 `refreshStatus` 回调通知主窗口刷新，实现控制器与窗口解耦。
3. **存读档与状态同步**：`ChessFrame` 限制游客、联机或 AI 思考期间不可读档；读档成功后依次清理动画、重置计时器、调用 `controller.refreshGame()` 彻底同步状态栏、历史列表和按钮可用性，若轮到 AI 则自动衔接应手。

## 2. 扩展功能 1：局域网联机对战与聊天（约 2 分钟）

1. **TCP 通信与健壮性优化（`LanSession`）**：
   - 支持房主 `ServerSocket` 建房与客户端 `Socket` 加入。
   - `getLocalLanAddresses()` 自动过滤 `virtualbox` 等虚拟网卡地址，避免玩家看到不可达 IP。
   - 建立连接后开启 `Socket.setKeepAlive(true)`，并在后台读线程异常断开时将底层断连原因暴露给界面提示用户。
2. **文本协议与联机聊天（`LanMessage` / `ChessFrame`）**：
   - 设计以空格分隔的 UTF-8 单行协议，覆盖 `HELLO`、`START`、`MOVE`、`RESIGN`、`DRAW_*`、`RESTART_*`、`BYE` 以及新增的 `CHAT`。
   - 菜单栏「联机 → 联机聊天」打开非阻塞聊天窗口 `showChatDialog()`，实时收发消息并在断线或重开时自动清理。
3. **线程安全与视角控制**：后台网络回调统一经 `SwingUtilities.invokeLater` 切回 EDT 更新界面；联机时由控制器限制玩家只能操作己方棋子，黑方棋盘自动翻转视角；联机悔棋通过双方确认协议配合成员 A 的悔棋逻辑完成。

## 3. 扩展功能 2：UI 重构、动画与走棋回放（约 2 分钟）

1. **视觉规范与统一弹窗（`ViewStyle` / `UiComponents`）**：
   - `ViewStyle` 统一管理水墨色板与跨平台字体回退。
   - `UiComponents` 封装了圆角面板、扁平化按钮、自定义输入框等组件，并新增统一模态对话框（`showMessage` / `showError` / `showConfirm` / `showDialog`），替代 Swing 原生粗糙的 `JOptionPane`。
2. **棋子滑行动画（`BoardPanel`）**：
   - 使用 `javax.swing.Timer` 配合 `System.nanoTime()` 时间戳插值计算进度，实现平滑的滑行与吃子视觉反馈，并在悔棋/回放后退时支持反向动画。
3. **走棋回放 / 复盘（`ChessFrame` / `BoardPanel` / `ChessController`）**：
   - 点击历史列表或底部 `|< < 播 > >|` 控制条，通过 `enterReplayStep()` 生成对应步数的临时棋盘快照，交给 `boardPanel.setDisplayBoard()` 展示，同时用 `controller.setReplayMode(true)` 拦截误操作；支持 `1400ms` 自动播放，退出后恢复真实棋盘。
   - （音效菜单开关与落点调用配合成员 A 的 `SoundPlayer` 模块。）

## 4. 收尾（约 10 秒）

以上就是我负责部分的实现与演示，接下来请成员 A 继续介绍棋谱导入、人机对战、悔棋、音效与战绩统计模块。谢谢老师！
