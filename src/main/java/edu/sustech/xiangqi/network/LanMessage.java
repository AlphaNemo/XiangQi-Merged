package edu.sustech.xiangqi.network;

/**
 * 局域网联机协议消息（UTF-8 单行文本，空格分隔）。
 */
public final class LanMessage {
    public enum Type {
        HELLO,
        START,
        MOVE,
        RESIGN,
        DRAW_OFFER,
        DRAW_ACCEPT,
        DRAW_REJECT,
        RESTART_REQ,
        RESTART_OK,
        RESTART_NO,
        UNDO_REQ,
        UNDO_OK,
        UNDO_NO,
        CHAT,
        BYE
    }

    private final Type type;
    private final String text;
    private final boolean flag;
    private final int fr;
    private final int fc;
    private final int tr;
    private final int tc;

    private LanMessage(Type type, String text, boolean flag, int fr, int fc, int tr, int tc) {
        this.type = type;
        this.text = text;
        this.flag = flag;
        this.fr = fr;
        this.fc = fc;
        this.tr = tr;
        this.tc = tc;
    }

    public Type getType() { return type; }
    public String getText() { return text; }
    public boolean getFlag() { return flag; }
    public int getFromRow() { return fr; }
    public int getFromCol() { return fc; }
    public int getToRow() { return tr; }
    public int getToCol() { return tc; }

    public static String sanitizeName(String name) {
        if (name == null || name.isBlank()) {
            return "玩家";
        }
        return name.trim().replaceAll("\\s+", "_");
    }

    public static String formatHello(String name) {
        return "HELLO " + sanitizeName(name);
    }

    public static String formatStart(String hostName, boolean guestIsRed) {
        return "START " + sanitizeName(hostName) + " " + (guestIsRed ? "RED" : "BLACK");
    }

    public static String formatMove(int fr, int fc, int tr, int tc) {
        return "MOVE " + fr + " " + fc + " " + tr + " " + tc;
    }

    public static String formatSimple(Type type) {
        return type.name();
    }

    public static String formatChat(String text) {
        String safe = text == null ? "" : text.replace('\r', ' ').replace('\n', ' ').trim();
        return "CHAT " + safe;
    }

    public static LanMessage parse(String rawLine) {
        if (rawLine == null) {
            return null;
        }
        String line = rawLine.trim();
        if (line.isEmpty()) {
            return null;
        }
        String[] parts = line.split("\\s+");
        Type type;
        try {
            type = Type.valueOf(parts[0]);
        } catch (IllegalArgumentException e) {
            return null;
        }

        return switch (type) {
            case HELLO -> parts.length >= 2
                    ? new LanMessage(type, parts[1], false, 0, 0, 0, 0)
                    : null;
            case START -> {
                if (parts.length < 3) {
                    yield null;
                }
                if (!"RED".equals(parts[2]) && !"BLACK".equals(parts[2])) {
                    yield null;
                }
                yield new LanMessage(type, parts[1], "RED".equals(parts[2]), 0, 0, 0, 0);
            }
            case MOVE -> {
                if (parts.length < 5) {
                    yield null;
                }
                try {
                    int fr = Integer.parseInt(parts[1]);
                    int fc = Integer.parseInt(parts[2]);
                    int tr = Integer.parseInt(parts[3]);
                    int tc = Integer.parseInt(parts[4]);
                    yield new LanMessage(type, "", false, fr, fc, tr, tc);
                } catch (NumberFormatException e) {
                    yield null;
                }
            }
            case CHAT -> {
                int space = line.indexOf(' ');
                if (space < 0 || space + 1 >= line.length()) {
                    yield null;
                }
                String content = line.substring(space + 1).trim();
                yield content.isEmpty() ? null : new LanMessage(type, content, false, 0, 0, 0, 0);
            }
            case RESIGN, DRAW_OFFER, DRAW_ACCEPT, DRAW_REJECT, RESTART_REQ, RESTART_OK, RESTART_NO,
                 UNDO_REQ, UNDO_OK, UNDO_NO, BYE ->
                    new LanMessage(type, "", false, 0, 0, 0, 0);
        };
    }
}
