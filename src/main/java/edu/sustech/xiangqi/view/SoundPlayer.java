package edu.sustech.xiangqi.view;

import edu.sustech.xiangqi.model.MoveRecord;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import java.util.Random;

/**
 * 行棋音效：用 javax.sound.sampled 直接合成短促的落子、吃子与将军提示音，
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

    /** 合成 16 位单声道 PCM：木鱼般的敲击 = 衰减正弦 + 短促噪声。 */
    private static byte[] synthesize(Sound sound) {
        int durationMs = switch (sound) {
            case MOVE -> 110;
            case CAPTURE -> 170;
            case CHECK -> 280;
        };
        int frames = (int) (SAMPLE_RATE * durationMs / 1000.0);
        byte[] data = new byte[frames * 2];
        Random noise = new Random(0x5A17L); // 固定种子，保证每次音色一致
        for (int i = 0; i < frames; i++) {
            double t = i / (double) SAMPLE_RATE;
            double sample = 0.0;
            switch (sound) {
                case MOVE -> {
                    double env = Math.min(1.0, t / 0.002) * Math.exp(-t * 42.0);
                    sample = env * (0.72 * Math.sin(2 * Math.PI * 520 * t)
                            + 0.22 * Math.sin(2 * Math.PI * 830 * t)
                            + 0.34 * (noise.nextDouble() * 2 - 1));
                }
                case CAPTURE -> {
                    double hit = t - 0.045;
                    double env = Math.min(1.0, t / 0.002) * Math.exp(-t * 30.0);
                    double env2 = hit > 0 ? Math.min(1.0, hit / 0.002) * Math.exp(-hit * 34.0) : 0.0;
                    sample = env * (0.65 * Math.sin(2 * Math.PI * 340 * t)
                            + 0.45 * (noise.nextDouble() * 2 - 1))
                            + env2 * (0.45 * Math.sin(2 * Math.PI * 260 * hit)
                            + 0.30 * (noise.nextDouble() * 2 - 1));
                }
                case CHECK -> {
                    double env = Math.min(1.0, t / 0.004) * Math.exp(-t * 11.0);
                    sample = 0.8 * env * (Math.sin(2 * Math.PI * 880 * t)
                            + 0.45 * Math.sin(2 * Math.PI * 1320 * t));
                }
            }
            short value = (short) (Math.max(-1.0, Math.min(1.0, sample * 0.6)) * Short.MAX_VALUE);
            data[i * 2] = (byte) (value & 0xFF);
            data[i * 2 + 1] = (byte) ((value >> 8) & 0xFF);
        }
        return data;
    }
}
