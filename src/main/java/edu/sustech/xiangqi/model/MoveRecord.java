package edu.sustech.xiangqi.model;

// 一步棋：起点、终点，以及被吃的棋子
public final class MoveRecord {
    private final Piece movedPiece;
    private final Piece capturedPiece;
    private final int fromRow;
    private final int fromCol;
    private final int toRow;
    private final int toCol;

    public MoveRecord(Piece movedPiece, Piece capturedPiece,
                      int fromRow, int fromCol, int toRow, int toCol) {
        this.movedPiece = movedPiece;
        this.capturedPiece = capturedPiece;
        this.fromRow = fromRow;
        this.fromCol = fromCol;
        this.toRow = toRow;
        this.toCol = toCol;
    }

    public int getFromRow() {
        return fromRow;
    }

    public int getFromCol() {
        return fromCol;
    }

    public int getToRow() {
        return toRow;
    }

    public int getToCol() {
        return toCol;
    }

    /** 供悔棋还原盘面：走动的棋子与被吃的棋子。 */
    public Piece getMovedPiece() {
        return movedPiece;
    }

    public Piece getCapturedPiece() {
        return capturedPiece;
    }

    public boolean hasCapture() {
        return capturedPiece != null;
    }

    public String getMovedPieceName() {
        return movedPiece == null ? "" : movedPiece.getName();
    }

    public String getCapturedPieceName() {
        return capturedPiece == null ? "" : capturedPiece.getName();
    }

    @Override
    public String toString() {
        String move = "(" + fromRow + "," + fromCol + ") -> (" + toRow + "," + toCol + ")";
        return hasCapture() ? move + " 吃" + getCapturedPieceName() : move;
    }
}
