package edu.sustech.xiangqi.view;

import javax.swing.Timer;
import java.util.function.Consumer;

/**
 * 单步限时倒计时管理器，基于 Swing {@link Timer} 运行在 EDT 上。
 */
final class GameClock {
    enum TimeControl {
        UNLIMITED("不限时", 0),
        STEP_30("单步 30 秒", 30),
        STEP_60("单步 60 秒", 60),
        STEP_120("单步 120 秒", 120);

        private final String displayName;
        private final int secondsPerMove;

        TimeControl(String displayName, int secondsPerMove) {
            this.displayName = displayName;
            this.secondsPerMove = secondsPerMove;
        }

        int getSecondsPerMove() {
            return secondsPerMove;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    private static final int TICK_MS = 200;
    private static final long LOW_TIME_THRESHOLD_MS = 10_000L;

    private final Runnable onUpdate;
    private final Consumer<Boolean> onTimeout;
    private final Timer tickTimer;

    private TimeControl control = TimeControl.UNLIMITED;
    private long redRemainingMs;
    private long blackRemainingMs;
    private boolean running;
    private boolean redTurn = true;
    private long lastTickMs;

    GameClock(Runnable onUpdate, Consumer<Boolean> onTimeout) {
        this.onUpdate = onUpdate;
        this.onTimeout = onTimeout;
        this.tickTimer = new Timer(TICK_MS, e -> tick());
    }

    TimeControl getTimeControl() {
        return control;
    }

    boolean isUnlimited() {
        return control == TimeControl.UNLIMITED;
    }

    void setTimeControl(TimeControl control) {
        if (control == null) {
            return;
        }
        this.control = control;
        reset();
    }

    void reset() {
        stop();
        long initialMs = control.getSecondsPerMove() * 1000L;
        redRemainingMs = initialMs;
        blackRemainingMs = initialMs;
        redTurn = true;
        onUpdate.run();
    }

    void start(boolean redTurn) {
        if (isUnlimited()) {
            stop();
            return;
        }
        long initialMs = control.getSecondsPerMove() * 1000L;
        redRemainingMs = initialMs;
        blackRemainingMs = initialMs;
        this.redTurn = redTurn;
        this.lastTickMs = System.currentTimeMillis();
        this.running = true;
        if (!tickTimer.isRunning()) {
            tickTimer.start();
        }
        onUpdate.run();
    }

    void switchTurn(boolean redTurn) {
        if (isUnlimited()) {
            stop();
            return;
        }
        if (!running) {
            start(redTurn);
            return;
        }
        if (this.redTurn == redTurn) {
            return;
        }
        long initialMs = control.getSecondsPerMove() * 1000L;
        redRemainingMs = initialMs;
        blackRemainingMs = initialMs;
        this.redTurn = redTurn;
        this.lastTickMs = System.currentTimeMillis();
        onUpdate.run();
    }

    void stop() {
        running = false;
        if (tickTimer.isRunning()) {
            tickTimer.stop();
        }
    }

    boolean isLowTime(boolean red) {
        if (isUnlimited() || !running || red != redTurn) {
            return false;
        }
        long remaining = red ? redRemainingMs : blackRemainingMs;
        return remaining > 0 && remaining < LOW_TIME_THRESHOLD_MS;
    }

    String formatTime(boolean red) {
        if (isUnlimited()) {
            return "--:--";
        }
        long ms = Math.max(0L, red ? redRemainingMs : blackRemainingMs);
        long totalSeconds = (ms + 999L) / 1000L;
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private void tick() {
        if (!running || isUnlimited()) {
            stop();
            return;
        }
        consumeElapsed();
        onUpdate.run();
        if (redRemainingMs <= 0L) {
            stop();
            onTimeout.accept(true);
        } else if (blackRemainingMs <= 0L) {
            stop();
            onTimeout.accept(false);
        }
    }

    private void consumeElapsed() {
        long now = System.currentTimeMillis();
        long delta = Math.max(0L, now - lastTickMs);
        lastTickMs = now;
        if (redTurn) {
            redRemainingMs = Math.max(0L, redRemainingMs - delta);
        } else {
            blackRemainingMs = Math.max(0L, blackRemainingMs - delta);
        }
    }
}
