package edu.sustech.xiangqi.controller;

import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.model.Piece;
import edu.sustech.xiangqi.view.BoardPanel;

import javax.swing.SwingUtilities;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

// 处理点击和选中状态
public class ChessController extends MouseAdapter {
    @FunctionalInterface
    public interface MoveCallback {
        void onMove(int fromRow, int fromCol, int toRow, int toCol);
    }

    private final Board board;
    private final BoardPanel boardPanel;
    private final Runnable refreshStatus;

    // 默认 -1 没有选中任何棋子
    private int selectedRow = -1;
    private int selectedCol = -1;
    // null 表示单机模式（红黑均可操作）；非 null 表示联机模式下仅允许操作对应颜色
    private Boolean localSideRed = null;
    private MoveCallback onLocalMove = null;

    public ChessController(Board board, BoardPanel boardPanel, Runnable refreshStatus) {
        this.board = board;
        this.boardPanel = boardPanel;
        this.refreshStatus = refreshStatus;
    }

    public void setNetworkMode(Boolean localSideRed, MoveCallback onLocalMove) {
        this.localSideRed = localSideRed;
        this.onLocalMove = onLocalMove;
        clearSelection();
    }

    public void refreshGame() {
        clearSelection();
        refreshStatus.run();
    }

    @Override
    public void mouseClicked(MouseEvent event) {
        if (!SwingUtilities.isLeftMouseButton(event)) {
            return;
        }

        Point position = boardPanel.getIntersectionAt(event.getX(), event.getY());
        if (position != null) {
            handleClick(position.y, position.x);
        }
    }

    private void handleClick(int row, int col) {
        if (board.isGameOver()) {
            return;
        }
        if (localSideRed != null && board.isRedTurn() != localSideRed) {
            return;
        }
        if (row == selectedRow && col == selectedCol) {
            clearSelection();
            return;
        }

        Piece clickedPiece = board.getPieceAt(row, col);
        if (selectedRow == -1) {
            if (clickedPiece != null && clickedPiece.isRed() == board.isRedTurn()) {
                select(row, col);
            }
            return;
        }

        // 点击另一枚己方棋子时切换选择
        Piece selectedPiece = board.getPieceAt(selectedRow, selectedCol);
        if (clickedPiece != null && selectedPiece != null
                && clickedPiece.isRed() == selectedPiece.isRed()) {
            select(row, col);
            return;
        }

        // 移动失败时保留选择，用户可以继续选择其他落点
        int fromRow = selectedRow;
        int fromCol = selectedCol;
        if (board.tryMove(fromRow, fromCol, row, col)) {
            refreshGame();
            if (onLocalMove != null) {
                onLocalMove.onMove(fromRow, fromCol, row, col);
            }
        }
    }

    private void select(int row, int col) {
        selectedRow = row;
        selectedCol = col;
        boardPanel.showSelection(row, col);
    }

    private void clearSelection() {
        selectedRow = -1;
        selectedCol = -1;
        boardPanel.showSelection(-1, -1);
    }
}
