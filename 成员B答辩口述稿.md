# 成员 B 答辩口述稿

## 0. 开场

各位老师好，我是成员 B。我负责基础任务的界面与交互控制，以及局域网联机（含聊天和断线检测）、UI 与统一弹窗、棋子滑行动画和走棋回放。

## 1. 界面、登录与交互

程序从 `Main` 启动，在 EDT 初始化账号、存档和战绩服务，进入 `LoginFrame`，支持登录、注册和游客模式，成功后通过回调进入 `ChessFrame`。

`BoardPanel` 负责绘制棋盘、棋子、选中高亮、合法落点提示、上一步标记和翻转视角。`ChessController` 负责鼠标坐标换算和“选子—切子—落子”流程，通过 `refreshStatus` 回调通知主窗口刷新。

存读档方面，游客、联机或 AI 思考期间禁用读档；读档成功后清理动画、重置计时器、调用 `controller.refreshGame()` 同步状态栏和历史列表，若人机模式下轮到电脑则自动触发应手。

## 2. 局域网联机与聊天

`LanSession` 基于 TCP 实现房主建房和客机加入：
- `getLocalLanAddresses()` 自动过滤回环和常见虚拟网卡，避免展示不可达地址。
- 连接建立后开启 `TCP_NODELAY` 和 `SO_KEEPALIVE`，后台读线程遇到异常时将断连原因传给界面。

协议 `LanMessage` 采用 UTF-8 单行文本、空格分隔，支持 `HELLO`、`START`、`MOVE`、`RESIGN`、`DRAW_*`、`RESTART_*`、`UNDO_*`、`CHAT` 和 `BYE`。所有网络回调经 `SwingUtilities.invokeLater()` 切回 EDT 更新界面。聊天使用非阻塞窗口，断线或重开时自动关闭。

## 3. UI、动画与回放

`ViewStyle` 管理配色与字体，`UiComponents` 封装常用控件和统一模态对话框（`showMessage`、`showError`、`showConfirm`、`showDialog`）。

`BoardPanel` 用 `javax.swing.Timer` 配合 `System.nanoTime()` 做棋子滑行插值，支持落子正向动画和悔棋/回放后退的反向动画。

复盘功能通过生成对应步数的临时 `Board` 交给 `boardPanel.setDisplayBoard()` 展示，同时用 `controller.setReplayMode(true)` 拦截棋盘点击，支持 `1400ms` 自动播放。音效的菜单开关和落点调用则配合 `SoundPlayer` 接口接入。

## 4. 结尾

我负责的部分介绍完毕，下面由成员 A 介绍棋谱导入、人机对战、悔棋、音效和战绩统计。谢谢老师。
