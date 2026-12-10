package edu.sustech.xiangqi.account;

import edu.sustech.xiangqi.persistence.LocalFiles;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

public final class AccountService {
    private final Path file;

    public AccountService(Path directory) {
        file = directory.resolve("accounts-plaintext.properties");
    }

    public void register(String username, char[] password) throws IOException {
        if (username.isBlank() || password.length == 0) {
            throw new IllegalArgumentException("请输入用户名和密码。");
        }
        Files.createDirectories(file.getParent());
        synchronized (AccountService.class) {
            try (FileChannel channel = FileChannel.open(file.resolveSibling("accounts.lock"),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock lock = channel.lock()) {
                Properties accounts = read();
                if (accounts.containsKey(username)) {
                    throw new IllegalArgumentException("用户名已存在。");
                }
                accounts.setProperty(username, new String(password));
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                accounts.store(output, null);
                LocalFiles.write(file, output.toByteArray());
            }
        }
    }

    public Session login(String username, char[] password) throws IOException {
        String storedPassword = read().getProperty(username);
        if (storedPassword != null && password.length > 0 && storedPassword.equals(new String(password))) {
            return new Session(username);
        }
        throw new IllegalArgumentException("用户名或密码错误。");
    }

    public Session guest() {
        return new Session(null);
    }

    private Properties read() throws IOException {
        Properties accounts = new Properties();
        try (var input = Files.newInputStream(file)) {
            accounts.load(input);
        } catch (NoSuchFileException e) {
            return accounts;
        } catch (IllegalArgumentException e) {
            throw new IOException("账号文件损坏。", e);
        }
        return accounts;
    }

    public static final class Session {
        private final String username;

        private Session(String username) {
            this.username = username;
        }

        public String username() {
            return username;
        }

        public boolean isGuest() {
            return username == null;
        }
    }
}
