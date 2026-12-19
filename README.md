# XiangQi-Merged

中国象棋课程项目合并版。当前已包含棋谱导入、局域网联机对战与人机对战（三档难度），棋规、账号、存读档、界面样式保持原有结构。

## 棋谱导入

运行 `edu.sustech.xiangqi.Main`，登录或选择游客进入棋盘界面，点击底部「导入棋谱」按钮，选择棋谱文本文件即可。

- 解析结果会在临时棋盘上逐步 `tryMove` 重放校验，**全部合法才一次性替换当前局面**；任何一步非法，原棋局完全不变，并提示出错步数与原因。
- 导入成功后自动清选中、重绘棋盘并刷新状态栏与上一步信息，可继续对局或存读档。
- 文件按 UTF-8 读取；检测到乱码时自动按 GBK 重试（兼容 Windows 记事本另存的 ANSI 文本）。

### 支持的棋谱格式

| 格式 | 示例 |
| --- | --- |
| 中文记谱 | `炮二平五 马8进7 前炮进四` |
| ICCS 风格坐标 | `h7e7 h0g2`（列 a~i 对应 0~8 列，行号直接是 `Board` 的 row 0~9） |
| 项目内部坐标 | `7,7-7,4` / `(7,7)->(7,4)` |
| 存档文本 | `GameSnapshot.toText()` 的输出，整份文件走 `Board.restore()` |

同时容忍回合序号 `1.`、结果标记 `1-0` / `0-1` / `*`、注释（`#`、`//`、`;`、`{...}`）、PGN 头信息行、空行与 UTF-8 BOM；前两类格式可混写在同一份棋谱里。

`manual/example-chinese.txt` 与 `manual/example-iccs.txt` 是同一局「中炮对屏风马」的两种写法，各 6 步，导入后盘面完全一致，可直接用来试功能。

### 代码入口

`model/ChessManual.java` 的 `ChessManual.importTo(Board board, String text)` 返回 `ImportResult`（是否成功、步数、消息、着法列表）；界面入口为 `view/ChessFrame.java` 的「导入棋谱」按钮。

## 人机对战（含难度设置）

底部「人机对战：关」按钮开启后玩家执红、电脑执黑自动应手；旁边「难度」下拉框可选三档：

| 难度 | 搜索层数 | 随机扰动 | 开局选点耗时（实测） |
| --- | --- | --- | --- |
| 简单 | 1 | 0~400 | ~2ms |
| 普通（默认） | 2 | 0~5 | ~20ms |
| 困难 | 3 | 无 | ~350ms |

层数越多越能算到对手应手，扰动越大越会「随手」。状态栏会显示当前难度与「电脑思考中...」；难度在电脑下一次走棋时生效。

人机与联机互斥：联机中不能开启人机，开启后创建/加入房间会提示先关闭。电脑思考期间禁用开关、难度框、导入棋谱与读取存档；导入棋谱或读档后若轮到黑方，电脑会自动应手。

实现见 `model/AiPlayer.java`（子力估值 + negamax 搜索，`chooseMove(board, aiRed, difficulty)`）与 `model/Board.java` 新增的 `getLegalMoves()` / `copyForSearch()`（搜索在副本上进行，不改变真实棋局）；计算放在后台线程 `xiangqi-ai`，不卡界面。

## 悔棋

右侧控件卡片新增「悔棋」按钮，撤销最后一步：还原起点棋子、终点被吃子、行棋方与将军状态，并清除终局/提和标记；无历史、电脑思考中、联机对弈时按钮禁用（联机需双方同意，故不开放单方悔棋）。

实现为 `model/Board.java` 的 `undo()`（返回 boolean），依赖 `MoveRecord` 新增的 `getMovedPiece()` / `getCapturedPiece()` 取回棋子对象；`ChessFrame.undoMove()` 撤销后调用 `controller.refreshGame()` 清除旧选中、刷新状态栏与右侧着法记录列表。

人机对战开启时一次撤销两步（电脑应手 + 玩家那步），回到玩家执红走棋，避免撤一步后电脑立刻重新应手。棋谱导入、存读档的历史与撤销结果保持一致。

## 行棋音效

菜单栏新增「音效 → 行棋音效」开关（默认开启），落子、吃子、将军分别播放不同提示音，三类按「吃子 > 将军 > 落子」优先级择一播放。音色对齐网上象棋游戏的主流做法（lichess 默认 104ms 干燥木质拍击、天天象棋的单次棋子触盘撞击声、象棋巫师/chess.com 的 MOVE / CAPTURE / CHECK 分离音效）：温暖的中低频木质体、极短促、无混响尾音、无音乐性泛音。

| 情况 | 音色 | 时长 |
| --- | --- | --- |
| 普通落子 | 单记 dry wooden tap（235Hz 非谐波共鸣 + 接触瞬态，16ms 后极轻回弹） | 120ms |
| 吃子 | 更沉的首击（190Hz）+ 58ms 后较轻的第二记，形成「啪—嗒」连击 | 220ms |
| 将军 | 落子声 + 短促提示铃（1180Hz，对应 chess.com 的 move-check） | 200ms |

音效由 `view/SoundPlayer.java` 用 `javax.sound.sampled` 现场合成 16 位单声道 PCM：木质体为正弦叠加非谐波泛音，接触瞬态由固定种子的带通噪声提供，整体快速指数衰减；经 `SourceDataLine` 在后台守护线程 `xiangqi-sound` 播放，**不需要任何外部音频文件**，也不会阻塞 Swing 事件派发线程；无音频设备时静默降级，不影响对局。

走棋落定的各处统一调用 `SoundPlayer.playMove(MoveRecord, boolean inCheck)`：本地走棋（`controller/ChessController.java`）、联机对手来棋、人机应手与复盘前进（`view/ChessFrame.java`）；复盘后退、悔棋、导入棋谱不发声。

## 子力差实时显示与走棋失败原因提示

- **子力差**：仅人机对战模式下在状态卡片显示「子力 红 X / 黑 Y · 差 ±N」，落子、悔棋、导入棋谱、读档后实时刷新；联机或单机模式隐藏。实现为 `AiPlayer.material(Board, boolean)`，`AiPlayer.evaluate()` 复用同一方法，界面与 AI 共用一份子力定义（车900/炮450/马400/士象200/兵卒100，过河兵卒 +60，将帅 10000）。
- **失败原因**：点击落子被棋规拒绝时，状态卡片显示具体原因（如「马走日，且不能蹩马腿」「不能送将或将帅照面」「现在轮到黑方走棋」），成功落子后自动清除。实现为 `Board.getLastMoveError()`，`tryMove()` 各失败分支经 `failMove()` 记录原因，成功落子与 `reset()` 后清空；`ChessController.setOnMoveFailed()` 在失败时通知界面。AI 搜索在 `copyForSearch()` 副本上进行，不会污染真实棋局的失败原因。

## 战绩统计

「账号 → 战绩统计」查看当前账号的总局数、胜/负/和、胜率、累计对局时长与最近一局结果；菜单项直接显示简写（如「战绩统计 · 3胜 1负 2和」），终局后自动刷新。游客不记录战绩，菜单项禁用并提示「需登录」。

- 终局（将死/困毙、认输、提和、单步超时）在 `ChessFrame.refreshStatus()` 统一检测，用 `resultRecorded` 保证一局只入账一次；主题切换、复盘退出等重绘不会重复计数。
- 统计口径：联机按本地方、人机按玩家（红方）、单机对弈按红方；对局时长从开局/重开/读档/导入棋谱时刻算到终局。
- 存储见 `persistence/StatsRepository.java`：沿用 `SaveRepository` 的用户名 SHA-256 文件名，落在 `~/.xiangqi/stats/<hash>.txt`，用 `Properties` + `LocalFiles` 原子写（与账号、存档一致）。`Stats` 快照提供 `getWinRate()` / `summary()`；写入失败时状态卡片给出提示，不影响对局。
- `Main` 注入 `StatsRepository`，`ChessFrame` 新增对应构造重载；旧的三参/四参构造仍可用（默认目录 `~/.xiangqi/stats`）。
