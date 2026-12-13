package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.model.MoveRecord;
import edu.sustech.xiangqi.model.Piece;

import javax.swing.*;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;

/**
 * 象棋棋盘的 Swing 视图，按 {@link Board} 的当前状态绘制棋盘、棋子和最近一步走棋。
 * 面板保存选中位置，并把鼠标像素坐标转换为棋盘交点，供控制器处理点击。
 * 棋盘坐标以左上角交点为原点，行号向下递增，列号向右递增，均从 0 开始。
 */
public final class BoardPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    // 所有尺寸都以像素为单位。CELL_SIZE 是相邻交点之间的距离。
    private static final int CELL_SIZE = 52;
    // 第一个交点相对面板左上角的偏移，也用于计算另一侧的留白。
    private static final int X_MARGIN = 40;
    private static final int Y_MARGIN = 40;
    private static final int PIECE_RADIUS = 21;
    // 点击范围比棋子圆面稍大，便于点中靠近边缘的位置。
    private static final int HIT_RADIUS = 23;

    private final Board board;
    // (-1, -1) 表示当前没有选中的棋子。
    private int highlightedRow = -1;
    private int highlightedCol = -1;
    // true 时翻转棋盘视角（黑方在下方）。
    private boolean flipped = false;

    /**
     * 创建绑定到指定棋盘模型的面板。
     *
     * @param board 绘制和命中检测所用的棋盘模型
     */
    public BoardPanel(Board board) {
        this.board = board;
        setBackground(new Color(246, 227, 192));
        setBorder(BorderFactory.createLineBorder(ViewStyle.BORDER));
        // N 个交点之间只有 N - 1 段间距，再加上两侧留白。
        setPreferredSize(new Dimension(
                X_MARGIN * 2 + CELL_SIZE * (Board.COLS - 1),
                Y_MARGIN * 2 + CELL_SIZE * (Board.ROWS - 1)));

    }

    /**
     * 查找面板内点击位置命中的棋盘交点。空交点也可以命中，作为走棋目标。
     *
     * @param x 相对面板左边缘的像素坐标
     * @param y 相对面板上边缘的像素坐标
     * @return 命中的交点，其中 {@code Point.x} 是列号，{@code Point.y} 是行号；未命中时返回 {@code null}
     */
    public Point getIntersectionAt(int x, int y) {
        // 扣除留白后，按交点间距取整，得到最近的行列坐标。
        int viewCol = (int) Math.round((x - X_MARGIN) / (double) CELL_SIZE);
        int viewRow = (int) Math.round((y - Y_MARGIN) / (double) CELL_SIZE);
        int col = flipped ? (Board.COLS - 1 - viewCol) : viewCol;
        int row = flipped ? (Board.ROWS - 1 - viewRow) : viewRow;
        if (!board.isInside(row, col)) {
            return null;
        }

        // 取整得到的是候选交点，再用距离平方判断点击是否落在其圆形命中区内。
        int dx = x - screenX(col);
        int dy = y - screenY(row);
        if (dx * dx + dy * dy > HIT_RADIUS * HIT_RADIUS) {
            return null;
        }
        return new Point(col, row);
    }

    /** 设置是否翻转棋盘视角（黑方在下方）并重绘。 */
    public void setFlipped(boolean flipped) {
        if (this.flipped != flipped) {
            this.flipped = flipped;
            repaint();
        }
    }

    public boolean isFlipped() {
        return flipped;
    }

    /**
     * 更新选中位置并请求 Swing 重绘。传入 {@code (-1, -1)} 可清除高亮。
     *
     * @param row 选中交点的行号
     * @param col 选中交点的列号
     */
    public void showSelection(int row, int col) {
        highlightedRow = row;
        highlightedCol = col;

        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        // 在副本上设置抗锯齿、颜色和线宽，绘制结束后释放该副本。
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // 从底到顶依次绘制棋盘、最近一步的标记和棋子，保证棋子位于网格线上方。
        drawBoard(g);
        MoveRecord last = board.getLastMove();
        if (last != null) {
            g.setColor(new Color(140, 73, 20));
            g.setStroke(new BasicStroke(2));
            markMove(g, last.getFromRow(), last.getFromCol());
            markMove(g, last.getToRow(), last.getToCol());
        }
        drawPieces(g);
        g.dispose();
    }

    // 以走棋起点或终点为中心画方框，框的半边长略大于棋子半径。
    private void markMove(Graphics2D g, int row, int col) {
        int radius = PIECE_RADIUS + 2;
        g.drawRect(screenX(col) - radius, screenY(row) - radius, radius * 2, radius * 2);
    }

    /** 绘制棋盘网格、九宫对角线和楚河汉界文字。 */
    private void drawBoard(Graphics2D g) {
        g.setColor(new Color(117, 83, 51));
        g.setStroke(new BasicStroke(1.5f));

        for (int row = 0; row < Board.ROWS; row++) {
            drawGridLine(g, row, 0, row, Board.COLS - 1);
        }
        // 河界位于第 4、5 行之间，只有左右边线贯穿河界。
        for (int col = 0; col < Board.COLS; col++) {
            if (col == 0 || col == Board.COLS - 1) {
                drawGridLine(g, 0, col, Board.ROWS - 1, col);
            } else {
                drawGridLine(g, 0, col, 4, col);
                drawGridLine(g, 5, col, Board.ROWS - 1, col);
            }
        }

        // 上下九宫各有两条对角线。
        drawGridLine(g, 0, 3, 2, 5);
        drawGridLine(g, 0, 5, 2, 3);
        drawGridLine(g, 7, 3, 9, 5);
        drawGridLine(g, 7, 5, 9, 3);

        g.setFont(new Font(Font.SERIF, Font.BOLD, 23));
        int riverY = (screenY(4) + screenY(5)) / 2;
        drawCenteredText(g, "楚 河", screenX(2), riverY);
        drawCenteredText(g, "汉 界", screenX(6), riverY);
    }

    /** 遍历棋盘交点，为每个非空交点绘制棋子及其选中效果。 */
    private void drawPieces(Graphics2D g) {
        for (int row = 0; row < Board.ROWS; row++) {
            for (int col = 0; col < Board.COLS; col++) {
                Piece piece = board.getPieceAt(row, col);
                if (piece == null) {
                    continue;
                }

                int x = screenX(col);
                int y = screenY(row);
                // 选中圆环与棋子同心，半径更大，露在棋子外缘。
                if (row == highlightedRow && col == highlightedCol) {
                    g.setColor(new Color(25, 102, 94));
                    g.setStroke(new BasicStroke(3));
                    int radius = PIECE_RADIUS + 5;
                    g.drawOval(x - radius, y - radius, radius * 2, radius * 2);
                }

                g.setColor(new Color(255, 248, 228));
                g.fillOval(x - PIECE_RADIUS, y - PIECE_RADIUS, PIECE_RADIUS * 2, PIECE_RADIUS * 2);
                g.setColor(new Color(120, 79, 45));
                g.setStroke(new BasicStroke(2));
                g.drawOval(x - PIECE_RADIUS, y - PIECE_RADIUS, PIECE_RADIUS * 2, PIECE_RADIUS * 2);
                g.setColor(piece.isRed() ? new Color(177, 43, 39) : new Color(43, 43, 43));
                g.setFont(new Font(Font.SERIF, Font.BOLD, 28));
                drawCenteredText(g, piece.getName(), x, y);
            }
        }
    }

    // 将线段两端的棋盘行列转换为面板像素坐标。
    private void drawGridLine(Graphics2D g, int fromRow, int fromCol, int toRow, int toCol) {
        g.drawLine(screenX(fromCol), screenY(fromRow), screenX(toCol), screenY(toRow));
    }

    /** 按当前字体将文字水平和垂直居中于指定的像素坐标。 */
    private void drawCenteredText(Graphics2D g, String text, int x, int y) {
        FontMetrics metrics = g.getFontMetrics();
        // drawString 接收的是基线坐标，通过字体的上升和下降高度换算基线位置。
        int baseline = y + (metrics.getAscent() - metrics.getDescent()) / 2;
        g.drawString(text, x - metrics.stringWidth(text) / 2, baseline);
    }

    // 根据列号计算交点中心的横向像素坐标。
    private int screenX(int col) {
        int viewCol = flipped ? (Board.COLS - 1 - col) : col;
        return X_MARGIN + viewCol * CELL_SIZE;
    }

    // 根据行号计算交点中心的纵向像素坐标。
    private int screenY(int row) {
        int viewRow = flipped ? (Board.ROWS - 1 - row) : row;
        return Y_MARGIN + viewRow * CELL_SIZE;
    }
}
