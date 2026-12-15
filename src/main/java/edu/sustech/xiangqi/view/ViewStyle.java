package edu.sustech.xiangqi.view;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 统一视觉常量、多主题配色与字体工具。
 */
final class ViewStyle {
    enum Theme {
        INK("水墨青绿"),
        WOOD("经典梨木"),
        DARK("夜幕暗黑");

        private final String displayName;

        Theme(String displayName) {
            this.displayName = displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private static Theme currentTheme = Theme.INK;

    static Color BACKGROUND = new Color(0xF4, 0xF5, 0xF3);
    static Color SURFACE = Color.WHITE;
    static Color SURFACE_MUTED = new Color(0xEE, 0xF1, 0xEE);

    static Color BOARD_BG_TOP = new Color(0xEF, 0xF3, 0xEE);
    static Color BOARD_BG_BOTTOM = new Color(0xE4, 0xEA, 0xE3);
    static Color BOARD_LINE = new Color(0x3C, 0x46, 0x42);

    static Color TEXT = new Color(0x1F, 0x26, 0x24);
    static Color MUTED_TEXT = new Color(0x66, 0x73, 0x6E);
    static Color BORDER = new Color(0xD8, 0xDF, 0xDA);

    static Color ACCENT = new Color(0x2F, 0x5D, 0x62);
    static Color ACCENT_HOVER = new Color(0x23, 0x47, 0x4B);
    static Color ACCENT_SOFT = new Color(0xE3, 0xEC, 0xED);

    static Color RED_PIECE = new Color(0xB8, 0x3B, 0x3B);
    static Color RED_SOFT = new Color(0xFA, 0xEB, 0xEB);
    static Color BLACK_PIECE = new Color(0x22, 0x29, 0x27);
    static Color PIECE_BG = new Color(0xFC, 0xFB, 0xF7);
    static Color LAST_MOVE = new Color(0x6B, 0x8E, 0x92);

    static Color RIVER_TEXT = new Color(0x52, 0x60, 0x5B);
    static Color PIECE_SHADOW = new Color(30, 40, 36, 38);
    static Color RED_INNER_RING = new Color(0xB8, 0x3B, 0x3B, 110);
    static Color BLACK_INNER_RING = new Color(0x22, 0x29, 0x27, 90);
    static Color HINT_DOT = new Color(0x2F, 0x5D, 0x62, 105);
    static Color HINT_CAPTURE = new Color(0xB8, 0x3B, 0x3B, 150);

    static Theme getTheme() {
        return currentTheme;
    }

    static void setTheme(Theme theme) {
        if (theme == null) {
            return;
        }
        currentTheme = theme;
        switch (theme) {
            case INK -> {
                BACKGROUND = new Color(0xF4, 0xF5, 0xF3);
                SURFACE = Color.WHITE;
                SURFACE_MUTED = new Color(0xEE, 0xF1, 0xEE);
                BOARD_BG_TOP = new Color(0xEF, 0xF3, 0xEE);
                BOARD_BG_BOTTOM = new Color(0xE4, 0xEA, 0xE3);
                BOARD_LINE = new Color(0x3C, 0x46, 0x42);
                TEXT = new Color(0x1F, 0x26, 0x24);
                MUTED_TEXT = new Color(0x66, 0x73, 0x6E);
                BORDER = new Color(0xD8, 0xDF, 0xDA);
                ACCENT = new Color(0x2F, 0x5D, 0x62);
                ACCENT_HOVER = new Color(0x23, 0x47, 0x4B);
                ACCENT_SOFT = new Color(0xE3, 0xEC, 0xED);
                RED_PIECE = new Color(0xB8, 0x3B, 0x3B);
                RED_SOFT = new Color(0xFA, 0xEB, 0xEB);
                BLACK_PIECE = new Color(0x22, 0x29, 0x27);
                PIECE_BG = new Color(0xFC, 0xFB, 0xF7);
                LAST_MOVE = new Color(0x6B, 0x8E, 0x92);
                RIVER_TEXT = new Color(0x52, 0x60, 0x5B);
                PIECE_SHADOW = new Color(30, 40, 36, 38);
                RED_INNER_RING = new Color(0xB8, 0x3B, 0x3B, 110);
                BLACK_INNER_RING = new Color(0x22, 0x29, 0x27, 90);
                HINT_DOT = new Color(0x2F, 0x5D, 0x62, 105);
                HINT_CAPTURE = new Color(0xB8, 0x3B, 0x3B, 150);
            }
            case WOOD -> {
                BACKGROUND = new Color(0xF3, 0xEC, 0xE1);
                SURFACE = new Color(0xFC, 0xF9, 0xF2);
                SURFACE_MUTED = new Color(0xEC, 0xE2, 0xD2);
                BOARD_BG_TOP = new Color(0xE8, 0xCF, 0xA6);
                BOARD_BG_BOTTOM = new Color(0xDC, 0xBD, 0x8A);
                BOARD_LINE = new Color(0x4A, 0x35, 0x20);
                TEXT = new Color(0x2E, 0x20, 0x13);
                MUTED_TEXT = new Color(0x73, 0x5D, 0x47);
                BORDER = new Color(0xD6, 0xC6, 0xAE);
                ACCENT = new Color(0x8C, 0x4A, 0x27);
                ACCENT_HOVER = new Color(0x70, 0x3A, 0x1D);
                ACCENT_SOFT = new Color(0xF0, 0xE0, 0xD2);
                RED_PIECE = new Color(0xB8, 0x2D, 0x2D);
                RED_SOFT = new Color(0xFA, 0xE8, 0xE6);
                BLACK_PIECE = new Color(0x2B, 0x21, 0x18);
                PIECE_BG = new Color(0xFD, 0xF7, 0xEB);
                LAST_MOVE = new Color(0x8C, 0x4A, 0x27);
                RIVER_TEXT = new Color(0x5C, 0x42, 0x28);
                PIECE_SHADOW = new Color(46, 32, 19, 46);
                RED_INNER_RING = new Color(0xB8, 0x2D, 0x2D, 115);
                BLACK_INNER_RING = new Color(0x2B, 0x21, 0x18, 95);
                HINT_DOT = new Color(0x8C, 0x4A, 0x27, 115);
                HINT_CAPTURE = new Color(0xB8, 0x2D, 0x2D, 160);
            }
            case DARK -> {
                BACKGROUND = new Color(0x1B, 0x1F, 0x23);
                SURFACE = new Color(0x25, 0x2B, 0x31);
                SURFACE_MUTED = new Color(0x2E, 0x36, 0x3E);
                BOARD_BG_TOP = new Color(0x2A, 0x32, 0x39);
                BOARD_BG_BOTTOM = new Color(0x22, 0x29, 0x30);
                BOARD_LINE = new Color(0x8A, 0x99, 0xA6);
                TEXT = new Color(0xE6, 0xED, 0xF3);
                MUTED_TEXT = new Color(0x9A, 0xA6, 0xB2);
                BORDER = new Color(0x3A, 0x44, 0x4E);
                ACCENT = new Color(0x58, 0xA6, 0xFF);
                ACCENT_HOVER = new Color(0x3D, 0x8B, 0xE8);
                ACCENT_SOFT = new Color(0x26, 0x38, 0x4D);
                RED_PIECE = new Color(0xE0, 0x6C, 0x75);
                RED_SOFT = new Color(0x3D, 0x26, 0x2A);
                BLACK_PIECE = new Color(0xD0, 0xD7, 0xDE);
                PIECE_BG = new Color(0x1F, 0x25, 0x2B);
                LAST_MOVE = new Color(0x58, 0xA6, 0xFF);
                RIVER_TEXT = new Color(0x9A, 0xA6, 0xB2);
                PIECE_SHADOW = new Color(0, 0, 0, 90);
                RED_INNER_RING = new Color(0xE0, 0x6C, 0x75, 125);
                BLACK_INNER_RING = new Color(0xD0, 0xD7, 0xDE, 105);
                HINT_DOT = new Color(0x58, 0xA6, 0xFF, 125);
                HINT_CAPTURE = new Color(0xE0, 0x6C, 0x75, 175);
            }
        }
    }

    private static final String UI_FONT_FAMILY = pickFont(
            new String[]{"Microsoft YaHei UI", "PingFang SC", "Noto Sans CJK SC"},
            Font.SANS_SERIF);
    private static final String SERIF_FONT_FAMILY = pickFont(
            new String[]{"KaiTi", "STKaiti", "FangSong", "Songti SC"},
            Font.SERIF);
    private static final String CALLIGRAPHY_FONT_FAMILY = pickFont(
            new String[]{"STXingkai", "华文行楷", "FZShuTi", "方正舒体", "LiSu", "隶书", "STLiti", "华文隶书", "KaiTi", "STKaiti"},
            SERIF_FONT_FAMILY);

    private ViewStyle() {
    }

    static Font uiFont(int style, float size) {
        return new Font(UI_FONT_FAMILY, style, Math.round(size)).deriveFont(size);
    }

    static Font serifFont(int style, float size) {
        return new Font(SERIF_FONT_FAMILY, style, Math.round(size)).deriveFont(size);
    }

    static Font calligraphyFont(int style, float size) {
        return new Font(CALLIGRAPHY_FONT_FAMILY, style, Math.round(size)).deriveFont(size);
    }

    private static String pickFont(String[] preferred, String fallback) {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String name : preferred) {
            if (available.contains(name)) {
                return name;
            }
        }
        return fallback;
    }
}
