package edu.sustech.xiangqi.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 棋谱导入：解析文本着法，在临时棋盘上逐步重放校验，成功后一次性恢复。
 *
 * 支持三类文本（前两类可在同一份棋谱里混用）：
 *   1. 中文记谱：炮二平五、马8进7、前炮进四、车9平8
 *   2. ICCS 坐标：h2e2、h2-e2（列 a~i 对应 0~8 列，行 0~9 对应 0~9 行）
 *      也接受本项目内部坐标：7,7-7,4 或 (7,7)->(7,4)
 *   3. 本项目存档文本：GameSnapshot.toText() 的输出（需整份文件都是存档）
 *
 * 允许出现回合序号（1. / 1．）、结果标记（1-0 / 0-1 / *）、
 * # // ; 行注释、{...} 段注释、PGN 头信息行和空行。
 *
 * 每一步都交给 Board.tryMove 校验；任何一步不合法，当前对局保持不变。
 */
public final class ChessManual {

    private ChessManual() { }

    /** 导入结果；失败时 message 指明出错位置，moves 为已成功重放的着法。 */
    public static final class ImportResult {
        private final boolean success;
        private final int moveCount;
        private final String message;
        private final List<MoveRecord> moves;

        private ImportResult(boolean success, int moveCount, String message, List<MoveRecord> moves) {
            this.success = success;
            this.moveCount = moveCount;
            this.message = message;
            this.moves = moves == null ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(moves));
        }

        public boolean isSuccess() { return success; }
        public int getMoveCount() { return moveCount; }
        public String getMessage() { return message; }
        public List<MoveRecord> getMoves() { return moves; }
    }

    /** 导入棋谱：成功时 board 变为棋谱终局；任何一步出错，board 保持原样。 */
    public static ImportResult importTo(Board board, String text) {
        if (board == null) {
            return fail("棋盘为空", 0, null);
        }
        text = stripBom(text);
        if (looksLikeSnapshot(text)) {
            return importSnapshot(board, text);
        }

        Board replay = new Board();
        List<MoveRecord> applied = new ArrayList<>();
        int step = 0;
        for (String token : tokenize(text)) {
            step++;
            List<int[]> candidates;
            try {
                candidates = resolve(replay, token);
            } catch (ManualException e) {
                return fail("第 " + step + " 步「" + token + "」：" + e.getMessage(), step - 1, applied);
            }
            // 同一纵线有多个同类棋子时，逐个试走，取第一个合法的
            boolean moved = false;
            for (int[] m : candidates) {
                if (replay.tryMove(m[0], m[1], m[2], m[3])) {
                    moved = true;
                    break;
                }
            }
            if (!moved) {
                return fail("第 " + step + " 步「" + token + "」不是合法着法", step - 1, applied);
            }
            applied.add(replay.getLastMove());
        }
        if (applied.isEmpty()) {
            return fail("棋谱中没有可导入的着法", 0, applied);
        }
        // 原子恢复：校验失败时当前对局完全不变
        if (!board.restore(replay.exportSnapshot())) {
            return fail("导入后状态校验失败，已保持原局面", 0, applied);
        }
        return new ImportResult(true, applied.size(), "成功导入 " + applied.size() + " 步", applied);
    }

    private static ImportResult fail(String message, int count, List<MoveRecord> moves) {
        return new ImportResult(false, count, message, moves);
    }

    private static String stripBom(String text) {
        return text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF'
                ? text.substring(1) : text;
    }

    // ---------- 存档文本 ----------

    private static boolean looksLikeSnapshot(String text) {
        if (text == null) {
            return false;
        }
        String[] lines = text.split("\\R", -1);
        if (lines.length < Board.ROWS) {
            return false;
        }
        for (int r = 0; r < Board.ROWS; r++) {
            String line = lines[r];
            if (line.length() != Board.COLS) {
                return false;
            }
            for (int c = 0; c < Board.COLS; c++) {
                if ("KAENRCPkaenrcp.".indexOf(line.charAt(c)) < 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private static ImportResult importSnapshot(Board board, String text) {
        try {
            if (!board.restore(GameSnapshot.fromText(text))) {
                return fail("存档校验失败，已保持原局面", 0, null);
            }
            int count = board.getHistory().size();
            return new ImportResult(true, count, "成功导入存档（" + count + " 步）", board.getHistory());
        } catch (IllegalArgumentException e) {
            return fail("存档格式错误：" + e.getMessage(), 0, null);
        }
    }

    // ---------- 文本切分 ----------

    private static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        if (text == null) {
            return tokens;
        }
        String cleaned = text.replaceAll("\\{[^}]*\\}", " ");
        for (String raw : cleaned.split("\\R")) {
            String line = raw.trim();
            for (String mark : new String[]{"//", "#", ";"}) {
                int p = line.indexOf(mark);
                if (p >= 0) {
                    line = line.substring(0, p).trim();
                }
            }
            if (line.isEmpty() || line.startsWith("[")) {
                continue;
            }
            line = line.replace("1/2-1/2", " ").replace("1-0", " ")
                    .replace("0-1", " ").replace("*", " ");
            line = line.replaceAll("\\d+[.．、]\\s*", " ");
            for (String token : line.split("[\\s\\u3000]+")) {
                if (!token.isEmpty()) {
                    tokens.add(token);
                }
            }
        }
        return tokens;
    }

    // ---------- 着法解析 ----------

    /** 返回候选着法 [fromRow, fromCol, toRow, toCol]，解析不了时抛异常。 */
    private static List<int[]> resolve(Board board, String token) throws ManualException {
        int[] coordinate = parseCoordinate(token);
        if (coordinate != null) {
            return Collections.singletonList(coordinate);
        }
        return parseChinese(board, token);
    }

    /** ICCS 坐标 h2e2，或本项目坐标 7,7-7,4。 */
    private static int[] parseCoordinate(String token) {
        String plain = token.toLowerCase().replace("-", "").replace(">", "").replace("=", "");
        if (plain.length() == 4 && isFile(plain.charAt(0)) && isRank(plain.charAt(1))
                && isFile(plain.charAt(2)) && isRank(plain.charAt(3))) {
            return new int[]{plain.charAt(1) - '0', plain.charAt(0) - 'a',
                    plain.charAt(3) - '0', plain.charAt(2) - 'a'};
        }
        String normalized = token.replace("(", "").replace(")", "")
                .replace("->", "-").replace("=", "-");
        String[] halves = normalized.split("-");
        if (halves.length == 2) {
            int[] from = parsePair(halves[0]);
            int[] to = parsePair(halves[1]);
            if (from != null && to != null) {
                return new int[]{from[0], from[1], to[0], to[1]};
            }
        }
        return null;
    }

    private static boolean isFile(char ch) { return ch >= 'a' && ch <= 'i'; }
    private static boolean isRank(char ch) { return ch >= '0' && ch <= '9'; }

    private static int[] parsePair(String text) {
        String[] parts = text.trim().split(",");
        if (parts.length != 2) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 中文记谱：[前/后] 棋子 纵线 动作 目标数字；前后标记可省略纵线。 */
    private static List<int[]> parseChinese(Board board, String token) throws ManualException {
        boolean red = board.isRedTurn();
        int i = 0;
        boolean front = false, back = false;
        char first = token.charAt(0);
        if (first == '前' || first == '后' || first == '後') {
            front = first == '前';
            back = !front;
            i++;
        }
        if (i >= token.length()) {
            throw new ManualException("缺少棋子名");
        }
        char pieceChar = token.charAt(i++);
        Class<? extends Piece> type = pieceType(pieceChar);
        if (type == null) {
            throw new ManualException("无法识别棋子「" + pieceChar + "」");
        }

        boolean hasFile = i < token.length() && number(token.charAt(i)) > 0;
        int fromCol = -1;
        if (hasFile) {
            fromCol = fileToCol(number(token.charAt(i++)), red);
        } else if (!front && !back) {
            throw new ManualException("缺少纵线编号");
        }
        if (i >= token.length()) {
            throw new ManualException("缺少动作");
        }
        char action = action(token.charAt(i++));
        if (action == 0) {
            throw new ManualException("无法识别动作（进/退/平）");
        }
        if (i >= token.length()) {
            throw new ManualException("缺少目标数字");
        }
        int target = number(token.charAt(i++));
        if (i != token.length()) {
            throw new ManualException("末尾有多余字符");
        }
        if (target < 1 || target > 9) {
            throw new ManualException("目标数字必须在 1~9 之间");
        }

        List<int[]> moves = new ArrayList<>();
        for (int[] from : candidates(board, type, red, hasFile ? fromCol : -1, front, back)) {
            int[] to = destination(type, red, from[0], from[1], action, target);
            if (to != null) {
                moves.add(new int[]{from[0], from[1], to[0], to[1]});
            }
        }
        if (moves.isEmpty()) {
            throw new ManualException("无法推算落点");
        }
        return moves;
    }

    private static List<int[]> candidates(Board board, Class<? extends Piece> type,
                                          boolean red, int col,
                                          boolean front, boolean back) throws ManualException {
        List<int[]> found = new ArrayList<>();
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                if (col >= 0 && c != col) {
                    continue;
                }
                Piece piece = board.getPieceAt(r, c);
                if (piece != null && piece.isRed() == red && type.isInstance(piece)) {
                    found.add(new int[]{r, c});
                }
            }
        }
        if (found.isEmpty()) {
            throw new ManualException((red ? "红方" : "黑方") + "找不到这枚棋子");
        }
        // 红方向上走（row 变小），黑方向下走（row 变大），"前"即更靠近对方
        if (front || back) {
            return Collections.singletonList(
                    front == red ? found.get(0) : found.get(found.size() - 1));
        }
        return found;
    }

    private static int[] destination(Class<? extends Piece> type, boolean red,
                                     int fromRow, int fromCol, char action, int number) {
        if (action == '平') {
            return point(fromRow, fileToCol(number, red));
        }
        // 进：朝对方方向；退：朝己方方向
        int sign = action == '进' ? (red ? -1 : 1) : (red ? 1 : -1);
        int toRow, toCol;
        if (type == HorsePiece.class || type == ElephantPiece.class || type == AdvisorPiece.class) {
            // 斜行棋子的数字是目标纵线，行差由棋子走法决定
            toCol = fileToCol(number, red);
            int dc = Math.abs(toCol - fromCol);
            int dr;
            if (type == HorsePiece.class) {
                dr = dc == 1 ? 2 : (dc == 2 ? 1 : -1);
            } else if (type == ElephantPiece.class) {
                dr = dc == 2 ? 2 : -1;
            } else {
                dr = dc == 1 ? 1 : -1;
            }
            if (dr < 0) {
                return null;
            }
            toRow = fromRow + sign * dr;
        } else {
            // 车炮兵将帅的数字是直进/直退的格数
            toRow = fromRow + sign * number;
            toCol = fromCol;
        }
        return point(toRow, toCol);
    }

    private static int[] point(int row, int col) {
        return row >= 0 && row < Board.ROWS && col >= 0 && col < Board.COLS
                ? new int[]{row, col} : null;
    }

    /** 红方从右往左数一至九，黑方从左往右数 1 到 9。 */
    private static int fileToCol(int file, boolean red) {
        return red ? 9 - file : file - 1;
    }

    private static Class<? extends Piece> pieceType(char ch) {
        switch (ch) {
            case '帅': case '帥': case '将': case '將': return GeneralPiece.class;
            case '仕': case '士': return AdvisorPiece.class;
            case '相': case '象': return ElephantPiece.class;
            case '马': case '馬': return HorsePiece.class;
            case '车': case '車': return RookPiece.class;
            case '炮': case '砲': return CannonPiece.class;
            case '兵': case '卒': return SoldierPiece.class;
            default: return null;
        }
    }

    private static int number(char ch) {
        if (ch >= '1' && ch <= '9') {
            return ch - '0';
        }
        if (ch >= '１' && ch <= '９') {
            return ch - '１' + 1;
        }
        int index = "一二三四五六七八九".indexOf(ch);
        return index < 0 ? -1 : index + 1;
    }

    private static char action(char ch) {
        if (ch == '进' || ch == '進') {
            return '进';
        }
        if (ch == '退') {
            return '退';
        }
        return ch == '平' ? '平' : 0;
    }

    private static final class ManualException extends Exception {
        private static final long serialVersionUID = 1L;
        ManualException(String message) { super(message); }
    }
}
