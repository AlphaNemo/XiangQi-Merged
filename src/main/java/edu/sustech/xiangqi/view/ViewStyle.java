package edu.sustech.xiangqi.view;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 现代极简水墨风统一视觉常量与字体工具。
 */
final class ViewStyle {
    static final Color BACKGROUND = new Color(0xF4, 0xF5, 0xF3);
    static final Color SURFACE = Color.WHITE;
    static final Color SURFACE_MUTED = new Color(0xEE, 0xF1, 0xEE);

    static final Color BOARD_BG_TOP = new Color(0xEF, 0xF3, 0xEE);
    static final Color BOARD_BG_BOTTOM = new Color(0xE4, 0xEA, 0xE3);
    static final Color BOARD_LINE = new Color(0x3C, 0x46, 0x42);

    static final Color TEXT = new Color(0x1F, 0x26, 0x24);
    static final Color MUTED_TEXT = new Color(0x66, 0x73, 0x6E);
    static final Color BORDER = new Color(0xD8, 0xDF, 0xDA);

    static final Color ACCENT = new Color(0x2F, 0x5D, 0x62);
    static final Color ACCENT_HOVER = new Color(0x23, 0x47, 0x4B);
    static final Color ACCENT_SOFT = new Color(0xE3, 0xEC, 0xED);

    static final Color RED_PIECE = new Color(0xB8, 0x3B, 0x3B);
    static final Color RED_SOFT = new Color(0xFA, 0xEB, 0xEB);
    static final Color BLACK_PIECE = new Color(0x22, 0x29, 0x27);
    static final Color PIECE_BG = new Color(0xFC, 0xFB, 0xF7);
    static final Color LAST_MOVE = new Color(0x6B, 0x8E, 0x92);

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
