package edu.sustech.xiangqi.persistence;

import edu.sustech.xiangqi.account.AccountService.Session;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Properties;

/**
 * 按账号持久化的战绩：胜/负/和、总局数、累计与最近一局时长。
 * 文件命名沿用 {@link SaveRepository} 的用户名哈希，写入复用 {@link LocalFiles} 的原子写。
 */
public final class StatsRepository {
    public enum Result { WIN, LOSS, DRAW }

    private static final String WINS = "wins";
    private static final String LOSSES = "losses";
    private static final String DRAWS = "draws";
    private static final String TOTAL_SECONDS = "totalSeconds";
    private static final String LAST_SECONDS = "lastSeconds";
    private static final String LAST_RESULT = "lastResult";

    private final Path directory;

    public StatsRepository(Path directory) {
        this.directory = directory;
    }

    /** 读取当前账号战绩；游客或尚无记录时返回全零快照。 */
    public synchronized Stats load(Session session) throws IOException {
        if (session == null || session.isGuest()) {
            return new Stats(0, 0, 0, 0L, 0L, "");
        }
        Properties props = new Properties();
        try (InputStream input = Files.newInputStream(slot(session))) {
            props.load(input);
        } catch (NoSuchFileException e) {
            return new Stats(0, 0, 0, 0L, 0L, "");
        } catch (IllegalArgumentException e) {
            throw new IOException("战绩文件损坏。", e);
        }
        try {
            return new Stats(
                    Integer.parseInt(props.getProperty(WINS, "0")),
                    Integer.parseInt(props.getProperty(LOSSES, "0")),
                    Integer.parseInt(props.getProperty(DRAWS, "0")),
                    Long.parseLong(props.getProperty(TOTAL_SECONDS, "0")),
                    Long.parseLong(props.getProperty(LAST_SECONDS, "0")),
                    props.getProperty(LAST_RESULT, ""));
        } catch (NumberFormatException e) {
            throw new IOException("战绩文件格式错误。", e);
        }
    }

    /** 记入一局结果并返回更新后的快照；游客不落盘。 */
    public synchronized Stats record(Session session, Result result, long durationSeconds) throws IOException {
        if (session == null || session.isGuest()) {
            return new Stats(0, 0, 0, 0L, 0L, "");
        }
        Stats current = load(session);
        long seconds = Math.max(0L, durationSeconds);
        Stats updated = switch (result) {
            case WIN -> new Stats(current.getWins() + 1, current.getLosses(), current.getDraws(),
                    current.getTotalSeconds() + seconds, seconds, Result.WIN.name());
            case LOSS -> new Stats(current.getWins(), current.getLosses() + 1, current.getDraws(),
                    current.getTotalSeconds() + seconds, seconds, Result.LOSS.name());
            case DRAW -> new Stats(current.getWins(), current.getLosses(), current.getDraws() + 1,
                    current.getTotalSeconds() + seconds, seconds, Result.DRAW.name());
        };

        Properties props = new Properties();
        props.setProperty(WINS, Integer.toString(updated.getWins()));
        props.setProperty(LOSSES, Integer.toString(updated.getLosses()));
        props.setProperty(DRAWS, Integer.toString(updated.getDraws()));
        props.setProperty(TOTAL_SECONDS, Long.toString(updated.getTotalSeconds()));
        props.setProperty(LAST_SECONDS, Long.toString(updated.getLastSeconds()));
        props.setProperty(LAST_RESULT, updated.getLastResult());
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        props.store(output, null);
        LocalFiles.write(slot(session), output.toByteArray());
        return updated;
    }

    private Path slot(Session session) throws IOException {
        try {
            byte[] name = session.getUsername().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] key = MessageDigest.getInstance("SHA-256").digest(name);
            return directory.resolve(HexFormat.of().formatHex(key) + ".txt");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("无法定位战绩文件。", e);
        }
    }

    /** 战绩快照，供界面展示，不持有仓库状态。 */
    public static final class Stats {
        private final int wins;
        private final int losses;
        private final int draws;
        private final long totalSeconds;
        private final long lastSeconds;
        private final String lastResult;

        private Stats(int wins, int losses, int draws, long totalSeconds, long lastSeconds, String lastResult) {
            this.wins = wins;
            this.losses = losses;
            this.draws = draws;
            this.totalSeconds = totalSeconds;
            this.lastSeconds = lastSeconds;
            this.lastResult = lastResult;
        }

        public int getWins() { return wins; }
        public int getLosses() { return losses; }
        public int getDraws() { return draws; }
        public long getTotalSeconds() { return totalSeconds; }
        public long getLastSeconds() { return lastSeconds; }
        public String getLastResult() { return lastResult; }

        public int getGames() {
            return wins + losses + draws;
        }

        /** 已完成对局中的胜率；无对局时返回 0。 */
        public double getWinRate() {
            int games = getGames();
            return games == 0 ? 0.0 : wins * 100.0 / games;
        }

        /** 菜单上的简写，如「3胜 1负 2和」。 */
        public String summary() {
            return wins + "胜 " + losses + "负 " + draws + "和";
        }

        public String lastResultText() {
            return switch (lastResult) {
                case "WIN" -> "胜";
                case "LOSS" -> "负";
                case "DRAW" -> "和";
                default -> "—";
            };
        }
    }
}
