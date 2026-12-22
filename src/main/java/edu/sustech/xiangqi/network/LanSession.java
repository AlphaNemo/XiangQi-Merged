package edu.sustech.xiangqi.network;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 基于 TCP Socket 的局域网联机会话，支持创建房间（房主）与加入房间（客机）。
 */
public final class LanSession {
    public static final int DEFAULT_PORT = 18888;
    private static final int CONNECT_TIMEOUT_MS = 5000;

    private final LanListener listener;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private volatile ServerSocket serverSocket;
    private volatile Socket socket;
    private volatile PrintWriter out;

    private LanSession(LanListener listener) {
        this.listener = listener;
    }

    /** 作为房主创建房间并在后台线程等待客机接入。 */
    public static LanSession host(int port, String localName, boolean hostIsRed, LanListener listener)
            throws IOException {
        LanSession session = new LanSession(listener);
        ServerSocket server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress(port));
        session.serverSocket = server;

        Thread worker = new Thread(() -> session.runHost(server, localName, hostIsRed), "xiangqi-lan-host");
        worker.setDaemon(true);
        worker.start();
        return session;
    }

    /** 作为客机在后台线程连接房主并完成握手。 */
    public static LanSession join(String host, int port, String localName, LanListener listener) {
        LanSession session = new LanSession(listener);
        Thread worker = new Thread(() -> session.runClient(host, port, localName), "xiangqi-lan-client");
        worker.setDaemon(true);
        worker.start();
        return session;
    }

    /** 获取本机可用的局域网 IPv4 地址列表，用于房主展示给对手。 */
    public static List<String> getLocalLanAddresses() {
        List<String> result = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual() || isLikelyVirtualInterface(ni)) {
                    continue;
                }
                for (InetAddress addr : Collections.list(ni.getInetAddresses())) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress() && addr.isSiteLocalAddress()) {
                        result.add(addr.getHostAddress());
                    }
                }
            }
        } catch (IOException ignored) {
            // 忽略网卡枚举异常，回退到空列表
        }
        return result;
    }

    private static boolean isLikelyVirtualInterface(NetworkInterface ni) {
        String name = (ni.getName() + " " + ni.getDisplayName()).toLowerCase();
        return name.contains("vmware")
                || name.contains("virtualbox")
                || name.contains("vbox")
                || name.contains("hyper-v")
                || name.contains("vethernet")
                || name.contains("wsl")
                || name.contains("docker")
                || name.contains("tailscale")
                || name.contains("zerotier")
                || name.contains("tap")
                || name.contains("tun")
                || name.contains("vpn");
    }

    private void runHost(ServerSocket server, String localName, boolean hostIsRed) {
        try {
            Socket client = server.accept();
            closeServerQuietly();
            if (closed.get()) {
                closeSocketQuietly(client);
                return;
            }
            attachSocket(client);

            BufferedReader in = new BufferedReader(
                    new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
            String helloLine = in.readLine();
            LanMessage hello = LanMessage.parse(helloLine);
            if (hello == null || hello.getType() != LanMessage.Type.HELLO) {
                disconnect("握手失败：无效的客户端消息");
                return;
            }

            boolean guestIsRed = !hostIsRed;
            sendLine(LanMessage.formatStart(localName, guestIsRed));
            listener.onConnected(hello.getText(), hostIsRed);
            readLoop(in);
        } catch (IOException e) {
            if (!closed.get()) {
                disconnect("等待连接失败：" + e.getMessage());
            }
        }
    }

    private void runClient(String host, int port, String localName) {
        try {
            Socket client = new Socket();
            client.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            if (closed.get()) {
                closeSocketQuietly(client);
                return;
            }
            attachSocket(client);

            BufferedReader in = new BufferedReader(
                    new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
            sendLine(LanMessage.formatHello(localName));

            String startLine = in.readLine();
            LanMessage start = LanMessage.parse(startLine);
            if (start == null || start.getType() != LanMessage.Type.START) {
                disconnect("握手失败：服务端未返回有效开局信息");
                return;
            }

            listener.onConnected(start.getText(), start.getFlag());
            readLoop(in);
        } catch (IOException e) {
            if (!closed.get()) {
                disconnect("连接房主失败：" + e.getMessage());
            }
        }
    }

    /** 配置 TCP 参数并绑定 UTF-8 行输出流。 */
    private void attachSocket(Socket s) throws IOException {
        s.setTcpNoDelay(true);   // 禁用 Nagle 算法，降低走棋与聊天延迟
        s.setKeepAlive(true);    // 开启心跳检测，及时感知异常断线
        this.socket = s;
        this.out = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    /** 后台守护线程的消息读取循环，解析单行文本协议并分发至回调。 */
    private void readLoop(BufferedReader in) {
        try {
            String line;
            while (!closed.get() && (line = in.readLine()) != null) {
                LanMessage msg = LanMessage.parse(line);
                if (msg == null) {
                    continue;
                }
                switch (msg.getType()) {
                    case MOVE -> listener.onMove(msg.getFromRow(), msg.getFromCol(), msg.getToRow(), msg.getToCol());
                    case RESIGN -> listener.onResign();
                    case DRAW_OFFER -> listener.onDrawOffer();
                    case DRAW_ACCEPT -> listener.onDrawResponse(true);
                    case DRAW_REJECT -> listener.onDrawResponse(false);
                    case RESTART_REQ -> listener.onRestartRequest();
                    case RESTART_OK -> listener.onRestartResponse(true);
                    case RESTART_NO -> listener.onRestartResponse(false);
                    case UNDO_REQ -> listener.onUndoRequest();
                    case UNDO_OK -> listener.onUndoResponse(true);
                    case UNDO_NO -> listener.onUndoResponse(false);
                    case CHAT -> listener.onChatMessage(msg.getText());
                    case BYE -> {
                        disconnect("对方已退出联机");
                        return;
                    }
                    default -> {
                        // 忽略握手阶段外的 HELLO/START
                    }
                }
            }
            if (!closed.get()) {
                disconnect("对方连接已断开");
            }
        } catch (IOException e) {
            if (!closed.get()) {
                String detail = e.getMessage();
                String reason = (detail == null || detail.isBlank())
                        ? "网络连接中断（" + e.getClass().getSimpleName() + "）"
                        : "网络连接中断（" + e.getClass().getSimpleName() + ": " + detail + "）";
                disconnect(reason);
            }
        }
    }

    public void sendMove(int fr, int fc, int tr, int tc) {
        sendLine(LanMessage.formatMove(fr, fc, tr, tc));
    }

    public void sendResign() {
        sendLine(LanMessage.formatSimple(LanMessage.Type.RESIGN));
    }

    public void sendDrawOffer() {
        sendLine(LanMessage.formatSimple(LanMessage.Type.DRAW_OFFER));
    }

    public void sendDrawResponse(boolean accepted) {
        sendLine(LanMessage.formatSimple(accepted ? LanMessage.Type.DRAW_ACCEPT : LanMessage.Type.DRAW_REJECT));
    }

    public void sendRestartRequest() {
        sendLine(LanMessage.formatSimple(LanMessage.Type.RESTART_REQ));
    }

    public void sendRestartResponse(boolean accepted) {
        sendLine(LanMessage.formatSimple(accepted ? LanMessage.Type.RESTART_OK : LanMessage.Type.RESTART_NO));
    }

    public void sendUndoRequest() {
        sendLine(LanMessage.formatSimple(LanMessage.Type.UNDO_REQ));
    }

    public void sendUndoResponse(boolean accepted) {
        sendLine(LanMessage.formatSimple(accepted ? LanMessage.Type.UNDO_OK : LanMessage.Type.UNDO_NO));
    }

    public void sendChat(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        sendLine(LanMessage.formatChat(text));
    }

    private synchronized void sendLine(String line) {
        PrintWriter writer = this.out;
        if (writer != null && !closed.get()) {
            writer.println(line);
            if (writer.checkError()) {
                disconnect("发送消息失败，连接已断开");
            }
        }
    }

    /** 主动关闭联机并尝试通知对方 BYE。 */
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        PrintWriter writer = this.out;
        if (writer != null) {
            try {
                writer.println(LanMessage.formatSimple(LanMessage.Type.BYE));
            } catch (Exception ignored) {
            }
        }
        closeServerQuietly();
        closeSocketQuietly(this.socket);
    }

    private void disconnect(String reason) {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        closeServerQuietly();
        closeSocketQuietly(this.socket);
        listener.onDisconnected(reason);
    }

    private void closeServerQuietly() {
        ServerSocket s = this.serverSocket;
        this.serverSocket = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static void closeSocketQuietly(Socket s) {
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }
}
