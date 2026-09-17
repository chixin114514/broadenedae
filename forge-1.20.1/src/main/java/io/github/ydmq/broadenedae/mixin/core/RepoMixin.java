package io.github.ydmq.broadenedae.mixin.core;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.client.gui.me.common.Repo;
import appeng.menu.me.common.GridInventoryEntry;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.client.AeTerminalViewBatchingSupport;
import io.github.ydmq.broadenedae.client.AeTerminalViewBatchingWindow;
import io.github.ydmq.broadenedae.client.AeTerminalViewBatchingSupport.DeferredRepoViewFlush;

@Mixin(value = Repo.class, remap = false)
public abstract class RepoMixin implements DeferredRepoViewFlush {
    @Unique
    private static final int BROADENEDAE_MIN_BATCH_ENTRY_COUNT = 512;

    @Unique
    private boolean broadenedae$pendingViewUpdate;

    @Unique
    private final AeTerminalViewBatchingWindow broadenedae$batchingWindow = new AeTerminalViewBatchingWindow();

    @Unique
    private int broadenedae$sessionPacketCount;

    @Unique
    private int broadenedae$sessionEntryCount;

    @Unique
    private int broadenedae$pendingPacketCount;

    @Unique
    private int broadenedae$pendingEntryCount;

    @Unique
    private long broadenedae$sessionStartedAtNanos;

    @Unique
    private long broadenedae$firstViewFlushAtNanos;

    @Unique
    private long broadenedae$updateViewStartedAtNanos;

    @Unique
    private int broadenedae$loggedUpdateViewCalls;

    @Invoker("handleUpdate")
    protected abstract void broadenedae$handleEntryUpdate(GridInventoryEntry entry);

    @Shadow
    public abstract void clear();

    @Shadow
    public abstract void updateView();

    @Inject(method = "updateView", at = @At("HEAD"))
    private void broadenedae$startUpdateViewTimer(CallbackInfo ci) {
        this.broadenedae$updateViewStartedAtNanos = System.nanoTime();
    }

    @Inject(method = "updateView", at = @At("RETURN"))
    private void broadenedae$logUpdateViewTimer(CallbackInfo ci) {
        long elapsedMillis = (System.nanoTime() - this.broadenedae$updateViewStartedAtNanos) / 1_000_000L;
        if (elapsedMillis < 10L && this.broadenedae$loggedUpdateViewCalls >= 5) {
            return;
        }

        this.broadenedae$loggedUpdateViewCalls++;
        BroadenedAeMod.LOGGER.debug("AE terminal Repo.updateView call={} took {} ms.", this.broadenedae$loggedUpdateViewCalls,
                elapsedMillis);
    }

    @Inject(method = "handleUpdate", at = @At("HEAD"), cancellable = true)
    private void broadenedae$batchMultipartFullUpdate(boolean fullUpdate, List<GridInventoryEntry> updates,
            CallbackInfo ci) {
        if (!this.broadenedae$batchingWindow.isActive()
                && (!fullUpdate || updates.size() < BROADENEDAE_MIN_BATCH_ENTRY_COUNT)) {
            return;
        }

        if (!this.broadenedae$batchingWindow.shouldBatchPacket(fullUpdate)) {
            return;
        }

        if (fullUpdate && !this.broadenedae$batchingWindow.isActive()) {
            this.clear();
            this.broadenedae$resetBatchSessionMetrics();
            this.broadenedae$sessionStartedAtNanos = System.nanoTime();
        }

        this.broadenedae$batchingWindow.onPacket(fullUpdate, AeTerminalViewBatchingSupport.currentClientTick());
        for (var entry : updates) {
            this.broadenedae$handleEntryUpdate(entry);
        }

        this.broadenedae$recordPacket(updates.size());
        this.broadenedae$pendingViewUpdate = true;
        AeTerminalViewBatchingSupport.enqueue(this);
        ci.cancel();
    }

    @Override
    public boolean broadenedae$flushDeferredViewUpdate(int currentClientTick) {
        if (!this.broadenedae$batchingWindow.isActive()) {
            return true;
        }

        if (!this.broadenedae$pendingViewUpdate) {
            if (!this.broadenedae$batchingWindow.shouldQuietFlush(currentClientTick)) {
                return false;
            }

            this.broadenedae$finishBatchSession(false);
            return true;
        }

        if (this.broadenedae$batchingWindow.shouldQuietFlush(currentClientTick)) {
            this.broadenedae$flushPendingView(true, currentClientTick);
            return true;
        }

        if (!this.broadenedae$batchingWindow.shouldProgressiveFlush(currentClientTick)) {
            return false;
        }

        this.broadenedae$flushPendingView(false, currentClientTick);
        return false;
    }

    @Unique
    private void broadenedae$recordPacket(int entryCount) {
        this.broadenedae$sessionPacketCount++;
        this.broadenedae$sessionEntryCount += entryCount;
        this.broadenedae$pendingPacketCount++;
        this.broadenedae$pendingEntryCount += entryCount;
    }

    @Unique
    private void broadenedae$flushPendingView(boolean finalFlush, int currentClientTick) {
        this.broadenedae$pendingViewUpdate = false;
        this.updateView();

        long now = System.nanoTime();
        if (this.broadenedae$firstViewFlushAtNanos == 0L) {
            this.broadenedae$firstViewFlushAtNanos = now;
        }

        if (finalFlush) {
            this.broadenedae$finishBatchSession(true);
            return;
        }

        this.broadenedae$batchingWindow.onProgressiveFlush(currentClientTick);
        this.broadenedae$logProgressiveFlush(now);
        this.broadenedae$pendingPacketCount = 0;
        this.broadenedae$pendingEntryCount = 0;
    }

    @Unique
    private void broadenedae$finishBatchSession(boolean closedAfterView) {
        long now = System.nanoTime();
        this.broadenedae$logBatchSessionSummary(now, closedAfterView);
        this.broadenedae$batchingWindow.endSession();
        this.broadenedae$resetBatchSessionMetrics();
    }

    @Unique
    private void broadenedae$logProgressiveFlush(long now) {
        long elapsedMillis = this.broadenedae$elapsedMillis(now);
        if (this.broadenedae$pendingPacketCount <= 1 && this.broadenedae$pendingEntryCount < 128
                && elapsedMillis < 50L) {
            return;
        }

        BroadenedAeMod.LOGGER.debug(
                "Progressively flushed AE terminal inventory update packets={} entries={} sessionPackets={} sessionEntries={} delayMs={}.",
                this.broadenedae$pendingPacketCount,
                this.broadenedae$pendingEntryCount,
                this.broadenedae$sessionPacketCount,
                this.broadenedae$sessionEntryCount,
                elapsedMillis);
    }

    @Unique
    private void broadenedae$logBatchSessionSummary(long now, boolean closedAfterView) {
        long totalDelayMillis = this.broadenedae$elapsedMillis(now);
        if (this.broadenedae$sessionPacketCount <= 1 && this.broadenedae$sessionEntryCount < 128
                && totalDelayMillis < 50L && this.broadenedae$batchingWindow.progressiveFlushCount() == 0) {
            return;
        }

        long firstFlushDelayMillis = this.broadenedae$firstViewFlushAtNanos == 0L ? totalDelayMillis
                : (this.broadenedae$firstViewFlushAtNanos - this.broadenedae$sessionStartedAtNanos) / 1_000_000L;
        BroadenedAeMod.LOGGER.debug(
                "Completed AE terminal inventory update session packets={} entries={} firstFlushDelayMs={} totalDelayMs={} progressiveFlushes={} closedAfterView={}.",
                this.broadenedae$sessionPacketCount,
                this.broadenedae$sessionEntryCount,
                firstFlushDelayMillis,
                totalDelayMillis,
                this.broadenedae$batchingWindow.progressiveFlushCount(),
                closedAfterView);
    }

    @Unique
    private long broadenedae$elapsedMillis(long now) {
        if (this.broadenedae$sessionStartedAtNanos == 0L) {
            return 0L;
        }

        return (now - this.broadenedae$sessionStartedAtNanos) / 1_000_000L;
    }

    @Unique
    private void broadenedae$resetBatchSessionMetrics() {
        this.broadenedae$pendingViewUpdate = false;
        this.broadenedae$sessionPacketCount = 0;
        this.broadenedae$sessionEntryCount = 0;
        this.broadenedae$pendingPacketCount = 0;
        this.broadenedae$pendingEntryCount = 0;
        this.broadenedae$sessionStartedAtNanos = 0L;
        this.broadenedae$firstViewFlushAtNanos = 0L;
    }
}
