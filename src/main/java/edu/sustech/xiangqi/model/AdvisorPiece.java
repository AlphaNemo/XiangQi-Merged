package edu.sustech.xiangqi.model;

// 红仕：每次斜走一格，不能离开红方九宫

public class AdvisorPiece extends Piece {
    public AdvisorPiece(boolean isRed) {
        super(isRed ? "仕" : "士", isRed);
    }

    @Override
    public boolean canMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        // 斜走一格，且不能离开己方九宫：红 7~9 行，黑 0~2 行
        int minRow = isRed() ? 7 : 0;
        int maxRow = isRed() ? 9 : 2;
        return Math.abs(toRow - fromRow) == 1
                && Math.abs(toCol - fromCol) == 1
                && fromRow >= minRow && fromRow <= maxRow
                && toRow >= minRow && toRow <= maxRow
                && fromCol >= 3 && fromCol <= 5
                && toCol >= 3 && toCol <= 5;
    }
}
