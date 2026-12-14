package edu.sustech.xiangqi.model;

public class ElephantPiece extends Piece {
    public ElephantPiece(boolean isRed) {
        super(isRed ? "相" : "象", isRed);
    }

    @Override
    public boolean canMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        int rowDiff = toRow - fromRow;
        int colDiff = toCol - fromCol;

        if (Math.abs(rowDiff) == 2 && Math.abs(colDiff) == 2) {
            // 象眼有子不能走，且不能过河：红留 5~9 行，黑留 0~4 行
            if (board.getPieceAt((fromRow + toRow) / 2, (fromCol + toCol) / 2) != null) {
                return false;
            }
            return isRed() ? toRow >= 5 : toRow <= 4;
        }

        return false; // 不是“田”字走法
    }
}

