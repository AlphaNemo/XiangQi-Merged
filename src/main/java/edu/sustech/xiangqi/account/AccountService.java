package edu.sustech.xiangqi.account;

import edu.sustech.xiangqi.persistence.LocalFiles;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
        file = directory.resolve("accounts-plaintext.properties");  //路径获取
    }

    public void register(String username, char[] password) throws IOException {
        if (username.isBlank() || password.length == 0) {
            throw new IllegalArgumentException("请输入用户名和密码。");
        }
        Files.createDirectories(file.getParent());  //创建父目录，不存在也不报错
        synchronized (AccountService.class) {  //获取 AccountService 类对象的锁
            try (FileChannel channel = FileChannel.open(file.resolveSibling("accounts.lock"), //找到账号文件同目录下的 accounts.lock，然后打开这个锁文件的通道
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);  //以写入模式打开锁文件，不存在则创建
                 FileLock lock = channel.lock()) {  //	获取锁文件的独占锁
                Properties accounts = read();  //解锁后读表
                if (accounts.containsKey(username)) {  //检查账号表里是否已经有这个用户名
                    throw new IllegalArgumentException("用户名已存在。");  //抛出错误，结束注册
                }
                accounts.setProperty(username, new String(password));  //密码转成String，加入RAM中的账号表
                ByteArrayOutputStream output = new ByteArrayOutputStream();  //创建内存缓冲区，用来接收账号表转换后的字节
                accounts.store(output, null);  //把整张账号表按 .properties 格式写进缓冲区。null 表示没有额外的注释文本
                LocalFiles.write(file, output.toByteArray());  //取出缓冲区里的字节，把整张更新后的账号表写回账号文件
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
        try (InputStream input = Files.newInputStream(file)) {  //磁盘账号存储写入缓冲区
            accounts.load(input);
        } catch (NoSuchFileException e) {
            return accounts;  //返回空的账户 properties
        } catch (IllegalArgumentException e) {
            throw new IOException("账号文件损坏。", e);
        }
        return accounts;
    }

    public static final class Session {  //会话类的定义
        private final String username;

        private Session(String username) {
            this.username = username;
        }

        public String getUsername() {
            return username;
        }

        public boolean isGuest() {
            return username == null;
        }
    }
}
