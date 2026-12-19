package edu.sustech.xiangqi.network;

/**
 * 局域网联机事件回调（由网络线程触发，UI 层应通过 SwingUtilities.invokeLater 处理）。
 */
public interface LanListener {
    void onConnected(String opponentName, boolean localIsRed);

    void onMove(int fromRow, int fromCol, int toRow, int toCol);

    void onResign();

    void onDrawOffer();

    void onDrawResponse(boolean accepted);

    void onRestartRequest();

    void onRestartResponse(boolean accepted);

    default void onUndoRequest() {}

    default void onUndoResponse(boolean accepted) {}

    default void onChatMessage(String text) {}

    void onDisconnected(String reason);
}
