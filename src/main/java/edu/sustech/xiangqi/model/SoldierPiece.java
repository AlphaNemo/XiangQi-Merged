package edu.sustech.xiangqi.model;

// 兵卒：未过河只能直进，过河后可直进或横走，不能后退

public class SoldierPiece extends Piece {
    public SoldierPiece(boolean isRed) {
        super(isRed ? "兵" : "卒", isRed);
    }

    @Override
    public boolean canMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        int rowDiff = toRow - fromRow;
        int colDiff = toCol - fromCol;
        int forward = isRed() ? -1 : 1;
        boolean crossedRiver = isRed() ? fromRow <= 4 : fromRow >= 5;

        if (rowDiff == forward && colDiff == 0) {
            return true;
        }
        return crossedRiver && rowDiff == 0 && Math.abs(colDiff) == 1;
    }
}
