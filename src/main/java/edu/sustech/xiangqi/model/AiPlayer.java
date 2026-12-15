package edu.sustech.xiangqi.model;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 简单的电脑棋手：按子力估值向前搜索若干层选最优走法。
 * 只通过 Board 的公开接口读取与模拟，不改变传入的棋盘。
 */
public final class AiPlayer {
    private static final int WIN = 100000;

    /** 难度：搜索层数越多、随机扰动越小，棋力越强。 */
    public enum Difficulty {
        EASY("简单", 1, 400),
        NORMAL("普通", 2, 5),
        HARD("困难", 3, 0);

        private final String label;
        private final int depth;
        private final int noise;

        Difficulty(String label, int depth, int noise) {
            this.label = label;
            this.depth = depth;
            this.noise = noise;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private AiPlayer() {
    }

    /** 默认「普通」难度。 */
    public static int[] chooseMove(Board board, boolean aiRed) {
        return chooseMove(board, aiRed, Difficulty.NORMAL);
    }

    /** 返回 [fr, fc, tr, tc]；当前无合法走法时返回 null。 */
    public static int[] chooseMove(Board board, boolean aiRed, Difficulty difficulty) {
        Difficulty level = difficulty == null ? Difficulty.NORMAL : difficulty;
        List<int[]> moves = board.getLegalMoves(aiRed);
        if (moves.isEmpty()) {
            return null;
        }

        int best = Integer.MIN_VALUE;
        int[] bestMove = moves.get(0);
        for (int[] move : moves) {
            Board next = board.copyForSearch();
            next.tryMove(move[0], move[1], move[2], move[3]);
            // 对手视角取负，即得自己视角的分数；随机扰动让低难度会「随手」
            int score = -search(next, !aiRed, level.depth - 1);
            if (level.noise > 0) {
                score += ThreadLocalRandom.current().nextInt(level.noise);
            }
            if (score > best) {
                best = score;
                bestMove = move;
            }
        }
        return bestMove;
    }

    /** negamax：返回从 side 一方视角看到的最优分数。 */
    private static int search(Board board, boolean side, int depth) {
        if (depth == 0 || board.isGameOver()) {
            return evaluate(board, side);
        }
        List<int[]> moves = board.getLegalMoves(side);
        if (moves.isEmpty()) {
            return evaluate(board, side);
        }

        int best = Integer.MIN_VALUE;
        for (int[] move : moves) {
            Board next = board.copyForSearch();
            next.tryMove(move[0], move[1], move[2], move[3]);
            int score = -search(next, !side, depth - 1);
            if (score > best) {
                best = score;
            }
        }
        return best;
    }

    /** 某方子力总和（含过河兵卒加成）：界面显示与 AI 估值共用同一份定义。 */
    public static int material(Board board, boolean red) {
        int total = 0;
        for (int r = 0; r < Board.ROWS; r++) {
            for (int c = 0; c < Board.COLS; c++) {
                Piece piece = board.getPieceAt(r, c);
                if (piece == null || piece.isRed() != red) {
                    continue;
                }
                int value = value(piece);
                // 过河的兵卒更有威胁
                if (piece instanceof SoldierPiece
                        && (piece.isRed() ? r <= 4 : r >= 5)) {
                    value += 60;
                }
                total += value;
            }
        }
        return total;
    }

    /** 从 side 视角评估局面：己方子力减对方子力。 */
    private static int evaluate(Board board, boolean side) {
        if (board.isGameOver()) {
            Boolean winner = board.getWinnerIsRed();
            return winner == null ? 0 : (winner == side ? WIN : -WIN);
        }
        return material(board, side) - material(board, !side);
    }

    private static int value(Piece piece) {
        if (piece instanceof GeneralPiece) return 10000;
        if (piece instanceof RookPiece) return 900;
        if (piece instanceof CannonPiece) return 450;
        if (piece instanceof HorsePiece) return 400;
        if (piece instanceof AdvisorPiece || piece instanceof ElephantPiece) return 200;
        return 100; // 兵、卒
    }
}
