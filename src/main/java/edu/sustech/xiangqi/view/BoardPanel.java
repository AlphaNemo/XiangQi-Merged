package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.model.MoveRecord;
import edu.sustech.xiangqi.model.Piece;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.List;

/**
 * 象棋棋盘的 Swing 视图，按 {@link Board} 的当前状态绘制水墨风棋盘、棋子、合法落点提示和最近一步走棋。
 * 面板保存选中位置，并把鼠标像素坐标转换为棋盘交点，供控制器处理点击。
 */
public final class BoardPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final int CELL_SIZE = 52;
    private static final int X_MARGIN = 40;
    private static final int Y_MARGIN = 40;
    private static final int PIECE_RADIUS = 21;
    private static final int HIT_RADIUS = 23;

    private static final Color RIVER_TEXT_COLOR = new Color(0x52, 0x60, 0x5B);
    private static final Color PIECE_SHADOW = new Color(30, 40, 36, 38);
    private static final Color RED_INNER_RING = new Color(0xB8, 0x3B, 0x3B, 110);
    private static final Color BLACK_INNER_RING = new Color(0x22, 0x29, 0x27, 90);
    private static final Color HINT_DOT_COLOR = new Color(0x2F, 0x5D, 0x62, 105);
    private static final Color HINT_CAPTURE_COLOR = new Color(0xB8, 0x3B, 0x3B, 150);

    private static final int[][] CANNON_MARKS = {
            {2, 1}, {2, 7}, {7, 1}, {7, 7}
    };
    private static final int[][] SOLDIER_MARKS = {
            {3, 0}, {3, 2}, {3, 4}, {3, 6}, {3, 8},
            {6, 0}, {6, 2}, {6, 4}, {6, 6}, {6, 8}
    };

    private final Board board;
    private int highlightedRow = -1;
    private int highlightedCol = -1;
    private boolean flipped = false;

    /**
     * 创建绑定到指定棋盘模型的面板。
     *
     * @param board 绘制和命中检测所用的棋盘模型
     */
    public BoardPanel(Board board) {
        this.board = board;
        setOpaque(true);
        setBackground(ViewStyle.BOARD_BG_TOP);
        setPreferredSize(new Dimension(
                X_MARGIN * 2 + CELL_SIZE * (Board.COLS - 1),
                Y_MARGIN * 2 + CELL_SIZE * (Board.ROWS - 1)));

        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                Point p = getIntersectionAt(e.getX(), e.getY());
                setCursor(Cursor.getPredefinedCursor(p != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });
    }

    /**
     * 查找面板内点击位置命中的棋盘交点。空交点也可以命中，作为走棋目标。
     */
    public Point getIntersectionAt(int x, int y) {
        int viewCol = (int) Math.round((x - X_MARGIN) / (double) CELL_SIZE);
        int viewRow = (int) Math.round((y - Y_MARGIN) / (double) CELL_SIZE);
        int col = flipped ? (Board.COLS - 1 - viewCol) : viewCol;
        int row = flipped ? (Board.ROWS - 1 - viewRow) : viewRow;
        if (!board.isInside(row, col)) {
            return null;
        }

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
     */
    public void showSelection(int row, int col) {
        highlightedRow = row;
        highlightedCol = col;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        GradientPaint bgGradient = new GradientPaint(
                0, 0, ViewStyle.BOARD_BG_TOP,
                0, getHeight(), ViewStyle.BOARD_BG_BOTTOM);
        g.setPaint(bgGradient);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);

        drawBoard(g);

        MoveRecord last = board.getLastMove();
        if (last != null) {
            drawLastMoveBrackets(g, last.getFromRow(), last.getFromCol());
            drawLastMoveBrackets(g, last.getToRow(), last.getToCol());
        }

        drawLegalMoveHints(g);
        drawPieces(g);
        g.dispose();
    }

    private void drawBoard(Graphics2D g) {
        g.setColor(ViewStyle.BOARD_LINE);

        // 双层外框：外粗内细，间隔 5px
        int left = X_MARGIN;
        int top = Y_MARGIN;
        int right = X_MARGIN + CELL_SIZE * (Board.COLS - 1);
        int bottom = Y_MARGIN + CELL_SIZE * (Board.ROWS - 1);
        g.setStroke(new BasicStroke(2.2f));
        g.drawRect(left - 5, top - 5, (right - left) + 10, (bottom - top) + 10);

        g.setStroke(new BasicStroke(1.2f));
        for (int row = 0; row < Board.ROWS; row++) {
            drawGridLine(g, row, 0, row, Board.COLS - 1);
        }
        for (int col = 0; col < Board.COLS; col++) {
            if (col == 0 || col == Board.COLS - 1) {
                drawGridLine(g, 0, col, Board.ROWS - 1, col);
            } else {
                drawGridLine(g, 0, col, 4, col);
                drawGridLine(g, 5, col, Board.ROWS - 1, col);
            }
        }

        // 九宫斜线
        drawGridLine(g, 0, 3, 2, 5);
        drawGridLine(g, 0, 5, 2, 3);
        drawGridLine(g, 7, 3, 9, 5);
        drawGridLine(g, 7, 5, 9, 3);

        // 14 处炮位与兵/卒位折角标记
        g.setStroke(new BasicStroke(1.2f));
        for (int[] pos : CANNON_MARKS) {
            drawStarMark(g, pos[0], pos[1]);
        }
        for (int[] pos : SOLDIER_MARKS) {
            drawStarMark(g, pos[0], pos[1]);
        }

        g.setColor(RIVER_TEXT_COLOR);
        g.setFont(ViewStyle.serifFont(Font.BOLD, 24f));
        int riverY = (screenY(4) + screenY(5)) / 2;
        drawCenteredText(g, "楚 河", screenX(2), riverY);
        drawCenteredText(g, "汉 界", screenX(6), riverY);
    }

    private void drawStarMark(Graphics2D g, int row, int col) {
        int x = screenX(col);
        int y = screenY(row);
        int viewCol = flipped ? (Board.COLS - 1 - col) : col;
        int gap = 4;
        int len = 6;

        if (viewCol > 0) {
            g.drawLine(x - gap, y - gap, x - gap - len, y - gap);
            g.drawLine(x - gap, y - gap, x - gap, y - gap - len);
            g.drawLine(x - gap, y + gap, x - gap - len, y + gap);
            g.drawLine(x - gap, y + gap, x - gap, y + gap + len);
        }
        if (viewCol < Board.COLS - 1) {
            g.drawLine(x + gap, y - gap, x + gap + len, y - gap);
            g.drawLine(x + gap, y - gap, x + gap, y - gap - len);
            g.drawLine(x + gap, y + gap, x + gap + len, y + gap);
            g.drawLine(x + gap, y + gap, x + gap, y + gap + len);
        }
    }

    private void drawLastMoveBrackets(Graphics2D g, int row, int col) {
        int x = screenX(col);
        int y = screenY(row);
        int r = PIECE_RADIUS + 3;
        int len = 8;

        g.setColor(ViewStyle.LAST_MOVE);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // 左上
        g.drawLine(x - r, y - r, x - r + len, y - r);
        g.drawLine(x - r, y - r, x - r, y - r + len);
        // 右上
        g.drawLine(x + r, y - r, x + r - len, y - r);
        g.drawLine(x + r, y - r, x + r, y - r + len);
        // 左下
        g.drawLine(x - r, y + r, x - r + len, y + r);
        g.drawLine(x - r, y + r, x - r, y + r - len);
        // 右下
        g.drawLine(x + r, y + r, x + r - len, y + r);
        g.drawLine(x + r, y + r, x + r, y + r - len);
    }

    private void drawLegalMoveHints(Graphics2D g) {
        if (highlightedRow < 0 || highlightedCol < 0) {
            return;
        }
        Piece selected = board.getPieceAt(highlightedRow, highlightedCol);
        if (selected == null) {
            return;
        }
        List<int[]> legalMoves = board.getLegalMoves(selected.isRed());
        for (int[] move : legalMoves) {
            if (move[0] != highlightedRow || move[1] != highlightedCol) {
                continue;
            }
            int tx = screenX(move[3]);
            int ty = screenY(move[2]);
            Piece target = board.getPieceAt(move[2], move[3]);
            if (target == null) {
                g.setColor(HINT_DOT_COLOR);
                int r = 6;
                g.fillOval(tx - r, ty - r, r * 2, r * 2);
            } else {
                g.setColor(HINT_CAPTURE_COLOR);
                g.setStroke(new BasicStroke(2.4f));
                int r = PIECE_RADIUS + 3;
                g.drawOval(tx - r, ty - r, r * 2, r * 2);
            }
        }
    }

    private void drawPieces(Graphics2D g) {
        Font pieceFont = ViewStyle.serifFont(Font.BOLD, 26f);
        for (int row = 0; row < Board.ROWS; row++) {
            for (int col = 0; col < Board.COLS; col++) {
                Piece piece = board.getPieceAt(row, col);
                if (piece == null) {
                    continue;
                }

                int x = screenX(col);
                int y = screenY(row);

                // 选中外环
                if (row == highlightedRow && col == highlightedCol) {
                    g.setColor(ViewStyle.ACCENT);
                    g.setStroke(new BasicStroke(2.6f));
                    int ringR = PIECE_RADIUS + 4;
                    g.drawOval(x - ringR, y - ringR, ringR * 2, ringR * 2);
                }

                // 底层微阴影
                g.setColor(PIECE_SHADOW);
                g.fillOval(x - PIECE_RADIUS + 1, y - PIECE_RADIUS + 2,
                        PIECE_RADIUS * 2, PIECE_RADIUS * 2);

                // 宣纸白底圆面
                g.setColor(ViewStyle.PIECE_BG);
                g.fillOval(x - PIECE_RADIUS, y - PIECE_RADIUS,
                        PIECE_RADIUS * 2, PIECE_RADIUS * 2);

                // 细外圈
                g.setColor(ViewStyle.BOARD_LINE);
                g.setStroke(new BasicStroke(1.6f));
                g.drawOval(x - PIECE_RADIUS, y - PIECE_RADIUS,
                        PIECE_RADIUS * 2, PIECE_RADIUS * 2);

                // 细内圈
                g.setColor(piece.isRed() ? RED_INNER_RING : BLACK_INNER_RING);
                g.setStroke(new BasicStroke(1.0f));
                int innerR = PIECE_RADIUS - 3;
                g.drawOval(x - innerR, y - innerR, innerR * 2, innerR * 2);

                // 棋子文字
                g.setColor(piece.isRed() ? ViewStyle.RED_PIECE : ViewStyle.BLACK_PIECE);
                g.setFont(pieceFont);
                drawCenteredText(g, piece.getName(), x, y);
            }
        }
    }

    private void drawGridLine(Graphics2D g, int fromRow, int fromCol, int toRow, int toCol) {
        g.drawLine(screenX(fromCol), screenY(fromRow), screenX(toCol), screenY(toRow));
    }

    private void drawCenteredText(Graphics2D g, String text, int x, int y) {
        FontMetrics metrics = g.getFontMetrics();
        int baseline = y + (metrics.getAscent() - metrics.getDescent()) / 2;
        g.drawString(text, x - metrics.stringWidth(text) / 2, baseline);
    }

    private int screenX(int col) {
        int viewCol = flipped ? (Board.COLS - 1 - col) : col;
        return X_MARGIN + viewCol * CELL_SIZE;
    }

    private int screenY(int row) {
        int viewRow = flipped ? (Board.ROWS - 1 - row) : row;
        return Y_MARGIN + viewRow * CELL_SIZE;
    }
}
