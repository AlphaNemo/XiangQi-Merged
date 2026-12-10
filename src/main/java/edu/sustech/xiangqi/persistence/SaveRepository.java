package edu.sustech.xiangqi.persistence;

import edu.sustech.xiangqi.account.AccountService.Session;
import edu.sustech.xiangqi.model.Board;
import edu.sustech.xiangqi.model.GameSnapshot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class SaveRepository {
    private final Path directory;

    public SaveRepository(Path directory) {
        this.directory = directory;
    }

    public void save(Session session, Board board) throws IOException {
        Path file = slot(session);
        LocalFiles.write(file, board.exportSnapshot().toText().getBytes(StandardCharsets.UTF_8));
    }

    public void load(Session session, Board board) throws IOException {
        Path file = slot(session);
        try {
            if (!board.restore(GameSnapshot.fromText(Files.readString(file)))) {
                throw new IOException("存档的棋局数据不一致。");
            }
        } catch (NoSuchFileException e) {
            throw new IOException("当前账号还没有存档。", e);
        } catch (IllegalArgumentException e) {
            throw new IOException("存档格式错误：" + e.getMessage(), e);
        }
    }

    private Path slot(Session session) throws IOException {
        if (session == null || session.isGuest()) {
            throw new IOException("登录后才能存档或读档。");
        }
        try {
            byte[] name = session.getUsername().getBytes(StandardCharsets.UTF_8);
            byte[] key = MessageDigest.getInstance("SHA-256").digest(name);
            return directory.resolve(HexFormat.of().formatHex(key) + ".txt");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("无法定位存档。", e);
        }
    }
}
