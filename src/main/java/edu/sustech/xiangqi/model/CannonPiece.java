package edu.sustech.xiangqi.model;

public class CannonPiece extends Piece {
    public CannonPiece() {
        this(true); // 默认红炮
    }
    public CannonPiece(boolean isRed) {
        super(isRed ? "炮" : "砲", isRed);
    }

    @Override
    public boolean canMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        // 1. 判断是否走直线（行或列必须有且仅有一个保持不变）
        if (fromRow != toRow && fromCol != toCol) {
            return false;
        }

        if (fromRow == toRow && fromCol == toCol) {
            return false;
        }

        int pieceCount = 0;

        if (fromRow == toRow) {
            int minCol = Math.min(fromCol, toCol);
            int maxCol = Math.max(fromCol, toCol);
            for (int c = minCol + 1; c < maxCol; c++) {
                if (board.getPieceAt(fromRow, c) != null) {
                    pieceCount++;
                }
            }
        } else {
            int minRow = Math.min(fromRow, toRow);
            int maxRow = Math.max(fromRow, toRow);
            for (int r = minRow + 1; r < maxRow; r++) {
                if (board.getPieceAt(r, fromCol) != null) {
                    pieceCount++;
                }
            }
        }

        Piece targetPiece = board.getPieceAt(toRow, toCol);

        if (targetPiece == null) {
            return pieceCount == 0;
        } else {
            if (targetPiece.isRed() != this.isRed()) {
                return pieceCount == 1;
            }
            return false;
        }
    }
}
