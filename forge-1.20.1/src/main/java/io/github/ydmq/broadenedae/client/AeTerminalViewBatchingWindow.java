package io.github.ydmq.broadenedae.client;

public final class AeTerminalViewBatchingWindow {
    public static final int QUIET_FLUSH_TICKS = 1;
    public static final int FIRST_PROGRESSIVE_FLUSH_TICKS = 2;
    public static final int PROGRESSIVE_FLUSH_INTERVAL_TICKS = 4;

    private boolean active;
    private int sessionStartedAtTick = Integer.MIN_VALUE;
    private int lastPacketAtTick = Integer.MIN_VALUE;
    private int lastProgressiveFlushAtTick = Integer.MIN_VALUE;
    private int progressiveFlushCount;

    public boolean shouldBatchPacket(boolean fullUpdate) {
        return fullUpdate || this.active;
    }

    public void onPacket(boolean fullUpdate, int currentClientTick) {
        if (!this.active) {
            this.active = true;
            this.sessionStartedAtTick = currentClientTick;
            this.lastProgressiveFlushAtTick = Integer.MIN_VALUE;
            this.progressiveFlushCount = 0;
        }

        this.lastPacketAtTick = currentClientTick;
    }

    public boolean isActive() {
        return this.active;
    }

    public boolean shouldQuietFlush(int currentClientTick) {
        return this.active && currentClientTick >= this.lastPacketAtTick + QUIET_FLUSH_TICKS;
    }

    public boolean shouldProgressiveFlush(int currentClientTick) {
        if (!this.active || this.shouldQuietFlush(currentClientTick)) {
            return false;
        }

        int targetTick = this.progressiveFlushCount == 0
                ? this.sessionStartedAtTick + FIRST_PROGRESSIVE_FLUSH_TICKS
                : this.lastProgressiveFlushAtTick + PROGRESSIVE_FLUSH_INTERVAL_TICKS;
        return currentClientTick >= targetTick;
    }

    public void onProgressiveFlush(int currentClientTick) {
        this.lastProgressiveFlushAtTick = currentClientTick;
        this.progressiveFlushCount++;
    }

    public int progressiveFlushCount() {
        return this.progressiveFlushCount;
    }

    public void endSession() {
        this.active = false;
        this.sessionStartedAtTick = Integer.MIN_VALUE;
        this.lastPacketAtTick = Integer.MIN_VALUE;
        this.lastProgressiveFlushAtTick = Integer.MIN_VALUE;
        this.progressiveFlushCount = 0;
    }
}
