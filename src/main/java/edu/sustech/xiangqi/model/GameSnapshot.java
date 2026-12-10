package edu.sustech.xiangqi.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 一局棋的导出数据：盘面 + 回合 + 完整历史 + 终局信息。 */
public final class GameSnapshot {
    private final String[] rows;
    private final boolean redTurn, redInCheck, blackInCheck, redDraw, blackDraw;
    private final List<MoveRecord> history;
    private final Board.GameResult result;
    private final String reason;

    public GameSnapshot(String[] rows, boolean redTurn, List<MoveRecord> history,
                        Board.GameResult result, String reason,
                        boolean redInCheck, boolean blackInCheck,
                        boolean redDraw, boolean blackDraw) {
        if (rows == null || rows.length != Board.ROWS) {
            throw bad("棋盘行数不合法");
        }
        this.rows = new String[Board.ROWS];
        int redK = 0, blackK = 0;
        for (int r = 0; r < Board.ROWS; r++) {
            String line = rows[r];
            if (line == null || line.length() != Board.COLS) {
                throw bad("棋盘第 " + r + " 行不合法");
            }
            for (int c = 0; c < Board.COLS; c++) {
                Piece p = fromCode(line.charAt(c)); // 无效棋子代码会直接抛异常
                if (p instanceof GeneralPiece) {
                    if (p.isRed()) {
                        redK++;
                    } else {
                        blackK++;
                    }
                }
            }
            this.rows[r] = line;
        }
        if (redK != 1 || blackK != 1) {
            throw bad("双方必须各有且仅有一个将帅");
        }
        if (result == null) {
            throw bad("对局结果不能为空");
        }
        this.result = result;
        this.reason = reason == null ? "" : reason;
        this.redTurn = redTurn;
        this.redInCheck = redInCheck;
        this.blackInCheck = blackInCheck;
        this.redDraw = redDraw;
        this.blackDraw = blackDraw;

        List<MoveRecord> copy = new ArrayList<>();
        if (history != null) {
            for (MoveRecord m : history) {
                if (m == null || !valid(m)) {
                    throw bad("走棋历史坐标不合法");
                }
                copy.add(m);
            }
        }
        this.history = Collections.unmodifiableList(copy);
        if (result == Board.GameResult.DRAW && "双方同意和棋".equals(this.reason)
                && !(redDraw && blackDraw)) {
            throw bad("和棋需要双方同意");
        }
    }

    private static IllegalArgumentException bad(String msg) {
        return new IllegalArgumentException(msg);
    }

    private static boolean valid(MoveRecord m) {
        return ok(m.getFromRow(), m.getFromCol()) && ok(m.getToRow(), m.getToCol())
                && !(m.getFromRow() == m.getToRow() && m.getFromCol() == m.getToCol());
    }

    private static boolean ok(int r, int c) {
        return r >= 0 && r < Board.ROWS && c >= 0 && c < Board.COLS;
    }

    public String[] getRows() { return rows.clone(); }
    public boolean isRedTurn() { return redTurn; }
    public List<MoveRecord> getHistory() { return history; }
    public Board.GameResult getResult() { return result; }
    public String getReason() { return reason; }
    public boolean isRedInCheck() { return redInCheck; }
    public boolean isBlackInCheck() { return blackInCheck; }
    public boolean isRedDrawRequested() { return redDraw; }
    public boolean isBlackDrawRequested() { return blackDraw; }

    /** 纯文本格式，成员 B 可直接写入存档文件。 */
    public String toText() {
        StringBuilder sb = new StringBuilder();
        for (String row : rows) {
            sb.append(row).append('\n');
        }
        sb.append(redTurn ? 'R' : 'B').append('\n');
        sb.append(result.name()).append('\n');
        sb.append(reason.replace('\n', ' ')).append('\n');
        sb.append(bit(redInCheck)).append(bit(blackInCheck))
                .append(bit(redDraw)).append(bit(blackDraw)).append('\n');
        for (MoveRecord m : history) {
            sb.append(m.getFromRow()).append(' ').append(m.getFromCol()).append(' ')
                    .append(m.getToRow()).append(' ').append(m.getToCol()).append('\n');
        }
        return sb.toString();
    }

    private static char bit(boolean b) {
        return b ? '1' : '0';
    }

    public static GameSnapshot fromText(String text) {
        if (text == null) {
            throw bad("存档内容为空");
        }
        String[] lines = text.split("\\R", -1);
        if (lines.length < 14) {
            throw bad("存档内容不完整");
        }
        String[] rows = Arrays.copyOf(lines, Board.ROWS);
        int i = Board.ROWS;

        String turn = lines[i++].trim();
        if (!"R".equals(turn) && !"B".equals(turn)) {
            throw bad("回合数据不合法");
        }
        Board.GameResult result;
        try {
            result = Board.GameResult.valueOf(lines[i++].trim());
        } catch (IllegalArgumentException e) {
            throw bad("对局结果不合法");
        }
        String reason = lines[i++];
        String flags = lines[i++];
        if (flags.length() != 4) {
            throw bad("状态标记不合法");
        }
        for (int k = 0; k < 4; k++) {
            if (flags.charAt(k) != '0' && flags.charAt(k) != '1') {
                throw bad("状态标记不合法");
            }
        }

        List<MoveRecord> history = new ArrayList<>();
        for (; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] p = line.split("\\s+");
            if (p.length != 4) {
                throw bad("走棋历史格式不合法");
            }
            try {
                history.add(new MoveRecord(null, null, Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]), Integer.parseInt(p[3])));
            } catch (NumberFormatException e) {
                throw bad("走棋历史坐标不合法");
            }
        }
        return new GameSnapshot(rows, "R".equals(turn), history, result, reason,
                flags.charAt(0) == '1', flags.charAt(1) == '1',
                flags.charAt(2) == '1', flags.charAt(3) == '1');
    }

    // 编码：K将帅 A士 E象 N马 R车 C炮 P兵卒；大写红、小写黑、. 为空
    static char toCode(Piece p) {
        if (p == null) {
            return '.';
        }
        char code;
        if (p instanceof GeneralPiece) {
            code = 'K';
        } else if (p instanceof AdvisorPiece) {
            code = 'A';
        } else if (p instanceof ElephantPiece) {
            code = 'E';
        } else if (p instanceof HorsePiece) {
            code = 'N';
        } else if (p instanceof RookPiece) {
            code = 'R';
        } else if (p instanceof CannonPiece) {
            code = 'C';
        } else if (p instanceof SoldierPiece) {
            code = 'P';
        } else {
            throw bad("未知棋子类型");
        }
        return p.isRed() ? Character.toUpperCase(code) : Character.toLowerCase(code);
    }

    static Piece fromCode(char ch) {
        if (ch == '.') {
            return null;
        }
        boolean red = Character.isUpperCase(ch);
        switch (Character.toUpperCase(ch)) {
            case 'K': return new GeneralPiece(red);
            case 'A': return new AdvisorPiece(red);
            case 'E': return new ElephantPiece(red);
            case 'N': return new HorsePiece(red);
            case 'R': return new RookPiece(red);
            case 'C': return new CannonPiece(red);
            case 'P': return new SoldierPiece(red);
            default: throw bad("无效棋子代码: " + ch);
        }
    }
}
