package edu.sustech.xiangqi.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 棋盘数据与对局状态，成员 A 负责。 */
public class Board {
    public static final int ROWS = 10, COLS = 9;

    /** 对局结果，供界面显示。 */
    public enum GameResult { ONGOING, RED_WIN, BLACK_WIN, DRAW }

    private final Piece[][] pieces = new Piece[ROWS][COLS];
    private List<MoveRecord> history = new ArrayList<>();
    private boolean redTurn = true, redInCheck, blackInCheck;
    private boolean redDraw, blackDraw;
    private GameResult result = GameResult.ONGOING;
    private String resultReason = "";
    // 最近一次 tryMove 失败的原因，供界面提示；成功落子后清空
    private String lastMoveError = "";

    public Board() {
        reset();
    }

    // 只用于走法模拟，不再重新摆子
    private Board(Piece[][] from) {
        for (int r = 0; r < ROWS; r++) {
            System.arraycopy(from[r], 0, pieces[r], 0, COLS);
        }
    }

    /** 开新局：红先、32 子复位、清空历史与将军/终局状态，对局中及结束后均可调用。 */
    public void reset() {
        for (Piece[] row : pieces) {
            Arrays.fill(row, null);
        }
        init();
        history.clear();
        redTurn = true;
        redInCheck = blackInCheck = false;
        redDraw = blackDraw = false;
        result = GameResult.ONGOING;
        resultReason = "";
        lastMoveError = "";
    }

    private void init() {
        pieces[9][0] = new RookPiece(true);
        pieces[9][1] = new HorsePiece(true);
        pieces[9][2] = new ElephantPiece(true);
        pieces[9][3] = new AdvisorPiece(true);
        pieces[9][4] = new GeneralPiece(true);
        pieces[9][5] = new AdvisorPiece(true);
        pieces[9][6] = new ElephantPiece(true);
        pieces[9][7] = new HorsePiece(true);
        pieces[9][8] = new RookPiece(true);
        pieces[7][1] = new CannonPiece(true);
        pieces[7][7] = new CannonPiece(true);
        for (int c = 0; c < COLS; c += 2) {
            pieces[6][c] = new SoldierPiece(true);
        }

        pieces[0][0] = new RookPiece(false);
        pieces[0][1] = new HorsePiece(false);
        pieces[0][2] = new ElephantPiece(false);
        pieces[0][3] = new AdvisorPiece(false);
        pieces[0][4] = new GeneralPiece(false);
        pieces[0][5] = new AdvisorPiece(false);
        pieces[0][6] = new ElephantPiece(false);
        pieces[0][7] = new HorsePiece(false);
        pieces[0][8] = new RookPiece(false);
        pieces[2][1] = new CannonPiece(false);
        pieces[2][7] = new CannonPiece(false);
        for (int c = 0; c < COLS; c += 2) {
            pieces[3][c] = new SoldierPiece(false);
        }
    }

    public boolean isInside(int row, int col) {
        return row >= 0 && row < ROWS && col >= 0 && col < COLS;
    }

    public Piece getPieceAt(int row, int col) {
        return isInside(row, col) ? pieces[row][col] : null;
    }

    // ---------- 供界面查询的状态 ----------

    public boolean isRedTurn() { return redTurn; }
    public boolean isInCheck(boolean red) { return red ? redInCheck : blackInCheck; }
    public boolean isGameOver() { return result != GameResult.ONGOING; }
    public GameResult getResult() { return result; }
    public String getResultReason() { return resultReason; }

    /** 最近一次走棋失败的具体原因；成功落子或重开一局后为空串。 */
    public String getLastMoveError() { return lastMoveError; }

    /** 胜方是否红方；和棋或未结束返回 null。 */
    public Boolean getWinnerIsRed() {
        return result == GameResult.RED_WIN ? Boolean.TRUE
                : result == GameResult.BLACK_WIN ? Boolean.FALSE : null;
    }

    public List<MoveRecord> getHistory() {
        return Collections.unmodifiableList(new ArrayList<>(history));
    }

    public MoveRecord getLastMove() {
        return history.isEmpty() ? null : history.get(history.size() - 1);
    }

    // ---------- 走棋：成功才换手、写历史、判将军与终局 ----------

    public boolean tryMove(int fr, int fc, int tr, int tc) {
        if (isGameOver()) {
            return failMove("对局已结束，请重开一局");
        }
        if (!isInside(fr, fc) || !isInside(tr, tc) || (fr == tr && fc == tc)) {
            return failMove("坐标不合法");
        }
        Piece piece = pieces[fr][fc];
        if (piece == null) {
            return failMove("起点没有棋子");
        }
        if (piece.isRed() != redTurn) {
            return failMove("现在轮到" + (redTurn ? "红方" : "黑方") + "走棋");
        }
        Piece target = pieces[tr][tc];
        if (target != null && target.isRed() == piece.isRed()) {
            return failMove("不能吃自己的棋子");
        }
        if (target instanceof GeneralPiece) {
            return failMove("不能直接吃将帅");
        }
        if (!piece.canMove(this, fr, fc, tr, tc)) {
            return failMove(illegalReason(piece));
        }
        if (!isSafeAfter(fr, fc, tr, tc, piece.isRed())) {
            return failMove("不能送将或将帅照面");
        }

        pieces[fr][fc] = null;
        pieces[tr][tc] = piece;
        history.add(new MoveRecord(piece, target, fr, fc, tr, tc));
        redTurn = !piece.isRed();
        redDraw = blackDraw = false;
        lastMoveError = "";
        refreshCheck();
        checkEnd(piece.isRed());
        return true;
    }

    /** 统一记录失败原因，返回 false 便于 tryMove 直接 return。 */
    private boolean failMove(String reason) {
        lastMoveError = reason;
        return false;
    }

    /** 按棋子类型给出走法被拒的具体原因。 */
    private static String illegalReason(Piece piece) {
        if (piece instanceof HorsePiece) return "马走日，且不能蹩马腿";
        if (piece instanceof ElephantPiece) return "象走田，不能塞象眼或过河";
        if (piece instanceof CannonPiece) return "炮吃子需隔一个炮架，不吃子只能走直线";
        if (piece instanceof RookPiece) return "车只能走直线，且中间不能有子";
        if (piece instanceof AdvisorPiece) return "士只能在九宫内斜走一步";
        if (piece instanceof GeneralPiece) return "将帅只能在九宫内直走一步";
        return "兵卒过河前只能直进，过河后可横走，不能后退";
    }

    /** 试走一步后 side 一方的将帅是否安全；无论结果都还原棋盘。 */
    private boolean isSafeAfter(int fr, int fc, int tr, int tc, boolean side) {
        Piece mover = pieces[fr][fc], captured = pieces[tr][tc];
        pieces[fr][fc] = null;
        pieces[tr][tc] = mover;
        boolean safe = !isGeneralAttacked(pieces, side);
        pieces[fr][fc] = mover;
        pieces[tr][tc] = captured;
        return safe;
    }

    private void refreshCheck() {
        redInCheck = isGeneralAttacked(pieces, true);
        blackInCheck = isGeneralAttacked(pieces, false);
    }

    /** 当前方无合法走法即负：被将军为将死，否则为困毙。 */
    private void checkEnd(boolean moverRed) {
        boolean opponent = !moverRed;
        if (hasAnyLegalMove(opponent)) {
            return;
        }
        result = moverRed ? GameResult.RED_WIN : GameResult.BLACK_WIN;
        resultReason = isInCheck(opponent) ? "将死" : "困毙";
    }

    private boolean hasAnyLegalMove(boolean side) {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                Piece piece = pieces[r][c];
                if (piece == null || piece.isRed() != side) {
                    continue;
                }
                for (int tr = 0; tr < ROWS; tr++) {
                    for (int tc = 0; tc < COLS; tc++) {
                        Piece target = pieces[tr][tc];
                        if ((r == tr && c == tc)
                                || (target != null && (target.isRed() == side || target instanceof GeneralPiece))) {
                            continue;
                        }
                        if (piece.canMove(this, r, c, tr, tc) && isSafeAfter(r, c, tr, tc, side)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** 列出 side 一方的全部合法走法，每个元素为 [fr, fc, tr, tc]。 */
    public List<int[]> getLegalMoves(boolean side) {
        List<int[]> moves = new ArrayList<>();
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                Piece piece = pieces[r][c];
                if (piece == null || piece.isRed() != side) {
                    continue;
                }
                for (int tr = 0; tr < ROWS; tr++) {
                    for (int tc = 0; tc < COLS; tc++) {
                        Piece target = pieces[tr][tc];
                        if ((r == tr && c == tc)
                                || (target != null && (target.isRed() == side || target instanceof GeneralPiece))) {
                            continue;
                        }
                        if (piece.canMove(this, r, c, tr, tc) && isSafeAfter(r, c, tr, tc, side)) {
                            moves.add(new int[]{r, c, tr, tc});
                        }
                    }
                }
            }
        }
        return moves;
    }

    /** 生成仅用于走法模拟的轻量副本：复制棋子与回合，不带历史。 */
    public Board copyForSearch() {
        Board copy = new Board(pieces);
        copy.redTurn = redTurn;
        return copy;
    }

    // ---------- 悔棋 ----------

    /** 撤销最后一步并回到该方行棋；无历史时返回 false，当前对局不变。 */
    public boolean undo() {
        if (history.isEmpty()) {
            return false;
        }
        MoveRecord last = history.remove(history.size() - 1);
        pieces[last.getFromRow()][last.getFromCol()] = last.getMovedPiece();
        pieces[last.getToRow()][last.getToCol()] = last.getCapturedPiece();
        redTurn = last.getMovedPiece().isRed();
        result = GameResult.ONGOING;
        resultReason = "";
        redDraw = blackDraw = false;
        refreshCheck();
        return true;
    }

    /** 将帅是否受攻：包含普通棋子攻击与双方将帅照面。 */
    private boolean isGeneralAttacked(Piece[][] pos, boolean red) {
        int gr = -1, gc = -1;
        for (int r = 0; r < ROWS && gr < 0; r++) {
            for (int c = 0; c < COLS; c++) {
                if (pos[r][c] instanceof GeneralPiece && pos[r][c].isRed() == red) {
                    gr = r;
                    gc = c;
                    break;
                }
            }
        }
        if (gr < 0) {
            return true;
        }

        // 同列从将帅向两侧找第一个棋子：若是对方将帅即为照面
        for (int d : new int[]{-1, 1}) {
            for (int r = gr + d; r >= 0 && r < ROWS; r += d) {
                Piece p = pos[r][gc];
                if (p == null) {
                    continue;
                }
                if (p instanceof GeneralPiece && p.isRed() != red) {
                    return true;
                }
                break;
            }
        }

        Board probe = new Board(pos);
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                Piece p = pos[r][c];
                if (p != null && p.isRed() != red && p.canMove(probe, r, c, gr, gc)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------- 认输与和棋 ----------

    public void resign(boolean red) {
        if (isGameOver()) {
            return;
        }
        result = red ? GameResult.BLACK_WIN : GameResult.RED_WIN;
        resultReason = "认输";
        redDraw = blackDraw = false;
    }

    /** 一方提和或同意，双方都同意才判和。 */
    public boolean requestDraw(boolean byRed) {
        if (isGameOver()) {
            return false;
        }
        if (byRed) {
            redDraw = true;
        } else {
            blackDraw = true;
        }
        if (redDraw && blackDraw) {
            result = GameResult.DRAW;
            resultReason = "双方同意和棋";
            return true;
        }
        return false;
    }

    public void cancelDraw(boolean byRed) {
        if (!isGameOver()) {
            if (byRed) {
                redDraw = false;
            } else {
                blackDraw = false;
            }
        }
    }

    public boolean hasDrawRequest(boolean byRed) {
        return byRed ? redDraw : blackDraw;
    }

    // ---------- 导出与恢复 ----------

    private String[] toRows() {
        String[] rows = new String[ROWS];
        for (int r = 0; r < ROWS; r++) {
            StringBuilder line = new StringBuilder(COLS);
            for (int c = 0; c < COLS; c++) {
                line.append(GameSnapshot.toCode(pieces[r][c]));
            }
            rows[r] = line.toString();
        }
        return rows;
    }

    public GameSnapshot exportSnapshot() {
        return new GameSnapshot(toRows(), redTurn, history, result, resultReason,
                redInCheck, blackInCheck, redDraw, blackDraw);
    }

    /** 校验失败返回 false，当前对局保持不变。 */
    public boolean restore(GameSnapshot s) {
        Board rebuilt = s == null ? null : replay(s);
        if (rebuilt == null) {
            return false;
        }
        for (int r = 0; r < ROWS; r++) {
            System.arraycopy(rebuilt.pieces[r], 0, pieces[r], 0, COLS);
        }
        history = rebuilt.history;
        redTurn = rebuilt.redTurn;
        result = rebuilt.result;
        resultReason = rebuilt.resultReason;
        redDraw = rebuilt.redDraw;
        blackDraw = rebuilt.blackDraw;
        redInCheck = rebuilt.redInCheck;
        blackInCheck = rebuilt.blackInCheck;
        return true;
    }

    /** 从开局重放历史：校验盘面/回合/终局，并补回每步的棋子与吃子信息。 */
    private Board replay(GameSnapshot s) {
        Board b = new Board();
        for (MoveRecord m : s.getHistory()) {
            if (!b.tryMove(m.getFromRow(), m.getFromCol(), m.getToRow(), m.getToCol())) {
                return null;
            }
        }

        if (!Arrays.equals(b.toRows(), s.getRows()) || b.redTurn != s.isRedTurn()
                || b.redInCheck != s.isRedInCheck() || b.blackInCheck != s.isBlackInCheck()) {
            return null;
        }
        if (!b.isGameOver()) {
            if ("认输".equals(s.getReason())
                    && (s.getResult() == GameResult.RED_WIN || s.getResult() == GameResult.BLACK_WIN)) {
                b.resign(s.getResult() == GameResult.BLACK_WIN);
            } else {
                if (s.isRedDrawRequested()) {
                    b.requestDraw(true);
                }
                if (s.isBlackDrawRequested()) {
                    b.requestDraw(false);
                }
            }
        }
        return b.result == s.getResult() && b.resultReason.equals(s.getReason())
                && b.redDraw == s.isRedDrawRequested() && b.blackDraw == s.isBlackDrawRequested()
                ? b : null;
    }
}
