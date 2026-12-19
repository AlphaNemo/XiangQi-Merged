package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.model.MoveRecord;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import java.util.Random;

/**
 * 行棋音效：参照主流在线象棋（lichess / chess.com / 天天象棋 / 象棋巫师）的
 * 「干燥木质棋子拍击」音色现场合成，走子、吃子、将军各一记短音，
 * 不依赖外部音频文件；播放在后台线程进行，避免阻塞 Swing 事件派发线程。
 */
public final class SoundPlayer {
    /** 三类行棋音效，按「吃子 &gt; 将军 &gt; 落子」的优先级择一播放。 */
    public enum Sound { MOVE, CAPTURE, CHECK }

    private static final float SAMPLE_RATE = 44100f;
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
    private static volatile boolean enabled = true;

    private SoundPlayer() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    /** 根据一步棋的结果播放对应音效；关闭音效或无音频设备时静默，不影响对局。 */
    public static void playMove(MoveRecord move, boolean inCheck) {
        if (move == null) {
            return;
        }
        play(move.hasCapture() ? Sound.CAPTURE : inCheck ? Sound.CHECK : Sound.MOVE);
    }

    public static void play(Sound sound) {
        if (!enabled || sound == null) {
            return;
        }
        byte[] pcm = synthesize(sound);
        Thread thread = new Thread(() -> playBlocking(pcm), "xiangqi-sound");
        thread.setDaemon(true);
        thread.start();
    }

    /** 打开音频线路写出 PCM；无音频设备时静默降级。 */
    private static void playBlocking(byte[] pcm) {
        try (SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT);
            line.start();
            line.write(pcm, 0, pcm.length);
            line.drain();
        } catch (LineUnavailableException | IllegalArgumentException ignored) {
            // 无音频设备或格式不支持时不影响对局
        }
    }

    /**
     * 合成 16 位单声道 PCM：以「中低频木质共鸣 + 极短接触瞬态 + 快速衰减」模拟
     * 棋子拍上木棋盘的 dry tap，不带混响尾音，贴近 lichess 默认 104ms 落子音。
     */
    private static byte[] synthesize(Sound sound) {
        int durationMs = switch (sound) {
            case MOVE -> 120;
            case CAPTURE -> 220;
            case CHECK -> 200;
        };
        int frames = (int) (SAMPLE_RATE * durationMs / 1000.0);
        byte[] data = new byte[frames * 2];
        WoodTap main = new WoodTap(0x5A17L);   // 固定种子，保证每次音色一致
        WoodTap second = new WoodTap(0x7C31L);
        for (int i = 0; i < frames; i++) {
            double t = i / (double) SAMPLE_RATE;
            double sample = 0.0;
            switch (sound) {
                case MOVE -> {
                    // 单记落子 + 一次极轻的回弹，干脆收尾
                    sample = main.value(t, 235, 34, 0.95)
                            + 0.16 * second.value(t - 0.016, 260, 60, 0.95);
                }
                case CAPTURE -> {
                    // 更沉的一记撞击，随后补一记较轻的「子被取走/落下」
                    sample = main.value(t, 190, 26, 1.0)
                            + 0.62 * second.value(t - 0.058, 275, 38, 0.95);
                }
                case CHECK -> {
                    // 落子声 + 短促提示铃，对应 chess.com 的 move-check 做法
                    double bell = Math.min(1.0, t / 0.002) * Math.exp(-t * 22.0)
                            * (Math.sin(2 * Math.PI * 1180 * t)
                            + 0.32 * Math.sin(2 * Math.PI * 1770 * t));
                    sample = main.value(t, 235, 34, 0.85) + 0.32 * bell;
                }
            }
            // 软限幅：接触瞬态峰值很高，硬裁剪会产生数字失真
            short value = (short) (Math.tanh(sample * 0.75) * Short.MAX_VALUE);
            data[i * 2] = (byte) (value & 0xFF);
            data[i * 2 + 1] = (byte) ((value >> 8) & 0xFF);
        }
        return data;
    }

    /** 一次木质敲击：非谐波中低频体 + 前几毫秒的带通噪声瞬态，指数衰减且无混响。 */
    private static final class WoodTap {
        private static final double NOISE_LP = 0.32;
        private final Random noise;
        private double lp1;
        private double lp2;

        WoodTap(long seed) {
            noise = new Random(seed);
        }

        /** @param t 相对击打时刻的秒数，负数表示尚未击打 */
        double value(double t, double freq, double decay, double level) {
            if (t < 0.0) {
                return 0.0;
            }
            double attack = Math.min(1.0, t / 0.0012);
            double env = attack * Math.exp(-t * decay);
            double body = 0.62 * Math.sin(2 * Math.PI * freq * t)
                    + 0.20 * Math.sin(2 * Math.PI * freq * 2.31 * t)
                    + 0.07 * Math.sin(2 * Math.PI * freq * 3.87 * t);

            // 两级一阶低通之差近似带通，把白噪染成棋子接触盘面的「嗒」
            double white = noise.nextDouble() * 2 - 1;
            lp1 += NOISE_LP * (white - lp1);
            lp2 += NOISE_LP * (lp1 - lp2);
            double contact = (lp1 - lp2) * 5.0 * Math.exp(-t * 110.0);

            return level * env * (body * 0.72 + contact * 1.4);
        }
    }
}
