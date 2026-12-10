package edu.sustech.xiangqi.model;

public class GeneralPiece extends Piece {
    public GeneralPiece() {
        this(true);
    }

    public GeneralPiece(boolean isRed) {
        super(isRed ? "帅" : "将", isRed);
    }

    @Override
    public boolean canMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        int minRow = isRed() ? 7 : 0;
        int maxRow = isRed() ? 9 : 2;
        if (fromRow < minRow || fromRow > maxRow || fromCol < 3 || fromCol > 5) {
            return false;
        }
        if (Math.abs(toRow - fromRow) + Math.abs(toCol - fromCol) != 1) {
            return false;
        }

        return toCol >= 3 && toCol <= 5 && toRow >= minRow && toRow <= maxRow;
    }
}

