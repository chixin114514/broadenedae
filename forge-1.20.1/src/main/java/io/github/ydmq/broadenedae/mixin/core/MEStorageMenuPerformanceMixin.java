package io.github.ydmq.broadenedae.mixin.core;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.api.config.Settings;
import appeng.api.config.ViewItems;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.ITerminalHost;
import appeng.api.storage.MEStorage;
import appeng.api.util.IConfigManager;
import appeng.core.sync.packets.MEInventoryUpdatePacket;
import appeng.me.service.CraftingService;
import appeng.me.service.helpers.NetworkCraftingProviders;
import appeng.menu.me.common.IncrementalUpdateHelper;
import appeng.menu.me.common.MEStorageMenu;
import io.github.ydmq.broadenedae.BroadenedAeMod;

@Mixin(value = MEStorageMenu.class, remap = false)
public abstract class MEStorageMenuPerformanceMixin {
    private static final long BROADENEDAE_SLOW_TERMINAL_TICK_MILLIS = 100L;
    private static final long BROADENEDAE_SLOW_TERMINAL_PHASE_MILLIS = 25L;
    private static final int BROADENEDAE_STAGED_CRAFTABLES_THRESHOLD = 2048;
    private static final int BROADENEDAE_INITIAL_CRAFTABLE_SCAN_BUDGET = 768;
    private static final int BROADENEDAE_INCREMENTAL_CRAFTABLE_SCAN_BUDGET = 4096;

    @Shadow
    @Final
    private IncrementalUpdateHelper updateHelper;

    @Shadow
    @Final
    private ITerminalHost host;

    @Shadow
    private IGridNode networkNode;

    @Shadow
    private IConfigManager serverCM;

    @Shadow
    private Set<AEKey> previousCraftables;

    @Shadow
    private KeyCounter previousAvailableStacks;

    @Shadow
    public abstract boolean isKeyVisible(AEKey key);

    @Unique
    private long broadenedae$terminalTickStartedAtNanos;

    @Unique
    private long broadenedae$craftablesNanos;

    @Unique
    private long broadenedae$availableStacksNanos;

    @Unique
    private long broadenedae$addChangesNanos;

    @Unique
    private long broadenedae$buildAndSendNanos;

    @Unique
    private int broadenedae$craftablesSize;

    @Unique
    private int broadenedae$availableStackKeyCount;

    @Unique
    private boolean broadenedae$wasFullUpdate;

    @Unique
    private int broadenedae$availableDeltaKeyCount;

    @Unique
    private int broadenedae$craftableAddCount;

    @Unique
    private int broadenedae$craftableRemoveCount;

    @Unique
    private int broadenedae$changedKeyCount;

    @Unique
    private long broadenedae$cachedCraftablesModifiedTick = Long.MIN_VALUE;

    @Unique
    private int broadenedae$cachedCraftablesFingerprint = Integer.MIN_VALUE;

    @Unique
    private Set<AEKey> broadenedae$publishedCraftables = Collections.emptySet();

    @Unique
    private final LinkedHashSet<AEKey> broadenedae$stagedCraftables = new LinkedHashSet<>();

    @Unique
    private Iterator<AEKey> broadenedae$craftableIterator = Collections.emptyIterator();

    @Unique
    private Iterator<AEKey> broadenedae$emittableIterator = Collections.emptyIterator();

    @Unique
    private boolean broadenedae$craftablesScanComplete = true;

    @Unique
    private int broadenedae$craftablesCandidateCount;

    @Invoker("getCraftablesFromGrid")
    protected abstract Set<AEKey> broadenedae$invokeGetCraftablesFromGrid();

    @Inject(method = { "broadcastChanges", "m_38946_" }, at = @At("HEAD"))
    private void broadenedae$startTerminalTickTimer(CallbackInfo ci) {
        this.broadenedae$terminalTickStartedAtNanos = System.nanoTime();
        this.broadenedae$craftablesNanos = 0L;
        this.broadenedae$availableStacksNanos = 0L;
        this.broadenedae$addChangesNanos = 0L;
        this.broadenedae$buildAndSendNanos = 0L;
        this.broadenedae$craftablesSize = -1;
        this.broadenedae$availableStackKeyCount = -1;
        this.broadenedae$wasFullUpdate = this.updateHelper.isFullUpdate();
        this.broadenedae$availableDeltaKeyCount = 0;
        this.broadenedae$craftableAddCount = 0;
        this.broadenedae$craftableRemoveCount = 0;
        this.broadenedae$changedKeyCount = 0;
    }

    @Redirect(method = { "broadcastChanges", "m_38946_" }, at = @At(value = "INVOKE", target = "Lappeng/menu/me/common/MEStorageMenu;getCraftablesFromGrid()Ljava/util/Set;"))
    private Set<AEKey> broadenedae$timeCraftablesLookup(MEStorageMenu instance) {
        long start = System.nanoTime();
        var craftables = this.broadenedae$getCraftablesForBroadcast();
        this.broadenedae$craftablesNanos += System.nanoTime() - start;
        this.broadenedae$craftablesSize = craftables == null ? 0 : craftables.size();
        return craftables;
    }

    @Redirect(method = { "broadcastChanges", "m_38946_" }, at = @At(value = "INVOKE", target = "Lappeng/api/storage/MEStorage;getAvailableStacks()Lappeng/api/stacks/KeyCounter;"))
    private KeyCounter broadenedae$timeAvailableStacksSnapshot(MEStorage storage) {
        long start = System.nanoTime();
        var availableStacks = storage.getAvailableStacks();
        this.broadenedae$availableStacksNanos += System.nanoTime() - start;
        this.broadenedae$availableStackKeyCount = availableStacks == null ? 0 : availableStacks.size();
        return availableStacks;
    }

    @Redirect(method = { "broadcastChanges", "m_38946_" }, at = @At(value = "INVOKE", target = "Lappeng/core/sync/packets/MEInventoryUpdatePacket$Builder;addChanges(Lappeng/menu/me/common/IncrementalUpdateHelper;Lappeng/api/stacks/KeyCounter;Ljava/util/Set;Lappeng/api/stacks/KeyCounter;)V"))
    private void broadenedae$timePacketChangeEncoding(MEInventoryUpdatePacket.Builder builder,
            IncrementalUpdateHelper updateHelper,
            KeyCounter availableStacks,
            Set<AEKey> craftables,
            KeyCounter requestableStacks) {
        this.broadenedae$captureUpdateComposition(updateHelper, craftables);
        long start = System.nanoTime();
        builder.addChanges(updateHelper, availableStacks, craftables, requestableStacks);
        this.broadenedae$addChangesNanos += System.nanoTime() - start;
    }

    @Redirect(method = { "broadcastChanges", "m_38946_" }, at = @At(value = "INVOKE", target = "Lappeng/core/sync/packets/MEInventoryUpdatePacket$Builder;buildAndSend(Ljava/util/function/Consumer;)V"))
    private void broadenedae$timePacketDispatch(MEInventoryUpdatePacket.Builder builder,
            Consumer<MEInventoryUpdatePacket> sender) {
        long start = System.nanoTime();
        builder.buildAndSend(sender);
        this.broadenedae$buildAndSendNanos += System.nanoTime() - start;
    }

    @Inject(method = { "broadcastChanges", "m_38946_" }, at = @At("RETURN"))
    private void broadenedae$logSlowTerminalTick(CallbackInfo ci) {
        long totalMillis = (System.nanoTime() - this.broadenedae$terminalTickStartedAtNanos) / 1_000_000L;
        long craftablesMillis = this.broadenedae$craftablesNanos / 1_000_000L;
        long availableMillis = this.broadenedae$availableStacksNanos / 1_000_000L;
        long addChangesMillis = this.broadenedae$addChangesNanos / 1_000_000L;
        long buildAndSendMillis = this.broadenedae$buildAndSendNanos / 1_000_000L;

        boolean slowTick = totalMillis >= BROADENEDAE_SLOW_TERMINAL_TICK_MILLIS
                || craftablesMillis >= BROADENEDAE_SLOW_TERMINAL_PHASE_MILLIS
                || availableMillis >= BROADENEDAE_SLOW_TERMINAL_PHASE_MILLIS
                || addChangesMillis >= BROADENEDAE_SLOW_TERMINAL_PHASE_MILLIS
                || buildAndSendMillis >= BROADENEDAE_SLOW_TERMINAL_PHASE_MILLIS;
        if (slowTick) {
            BroadenedAeMod.LOGGER.debug("Slow AE terminal tick total={}ms fullUpdate={} craftables={}ms/{} available={}ms/{} addChanges={}ms buildAndSend={}ms.",
            totalMillis,
            this.broadenedae$wasFullUpdate,
            craftablesMillis,
            this.broadenedae$craftablesSize,
            availableMillis,
            this.broadenedae$availableStackKeyCount,
            addChangesMillis,
            buildAndSendMillis);
        }

        if (!this.broadenedae$wasFullUpdate && !this.broadenedae$isLargeTerminalDelta()) {
            return;
        }

        BroadenedAeMod.LOGGER.debug(
                "AE terminal update fullUpdate={} visibleStacks={} visibleCraftables={} changedKeys={} availableDeltaKeys={} craftableAdds={} craftableRemoves={}.",
                this.broadenedae$wasFullUpdate,
                this.broadenedae$availableStackKeyCount,
                this.broadenedae$craftablesSize,
                this.broadenedae$changedKeyCount,
                this.broadenedae$availableDeltaKeyCount,
                this.broadenedae$craftableAddCount,
                this.broadenedae$craftableRemoveCount);
    }

    @Unique
    private void broadenedae$captureUpdateComposition(IncrementalUpdateHelper updateHelper, Set<AEKey> craftables) {
        this.broadenedae$availableDeltaKeyCount = this.previousAvailableStacks == null ? 0
                : this.previousAvailableStacks.keySet().size();
        this.broadenedae$craftableAddCount = 0;
        this.broadenedae$craftableRemoveCount = 0;
        this.broadenedae$changedKeyCount = 0;

        Set<AEKey> previousCraftablesSnapshot = this.previousCraftables == null ? Collections.emptySet()
                : this.previousCraftables;
        Set<AEKey> currentCraftables = craftables == null ? Collections.emptySet() : craftables;
        for (var key : updateHelper) {
            this.broadenedae$changedKeyCount++;
            boolean wasCraftable = previousCraftablesSnapshot.contains(key);
            boolean isCraftable = currentCraftables.contains(key);
            if (!wasCraftable && isCraftable) {
                this.broadenedae$craftableAddCount++;
            } else if (wasCraftable && !isCraftable) {
                this.broadenedae$craftableRemoveCount++;
            }
        }
    }

    @Unique
    private boolean broadenedae$isLargeTerminalDelta() {
        return this.broadenedae$changedKeyCount >= 128 || this.broadenedae$availableDeltaKeyCount >= 128
                || this.broadenedae$craftableAddCount + this.broadenedae$craftableRemoveCount >= 64;
    }

    @Unique
    private Set<AEKey> broadenedae$getCraftablesForBroadcast() {
        return this.broadenedae$invokeGetCraftablesFromGrid();
    }

    @Unique
    private boolean broadenedae$shouldShowCraftables() {
        if (this.serverCM == null || !this.serverCM.hasSetting(Settings.VIEW_MODE)) {
            return true;
        }

        var currentView = (ViewItems) this.serverCM.getSetting(Settings.VIEW_MODE);
        return currentView != ViewItems.STORED;
    }

    @Unique
    private int broadenedae$computeCraftablesFingerprint() {
        Object currentView = null;
        if (this.serverCM != null && this.serverCM.hasSetting(Settings.VIEW_MODE)) {
            currentView = this.serverCM.getSetting(Settings.VIEW_MODE);
        }

        List<?> viewCells = ((MEStorageMenu) (Object) this).getViewCells();
        return Objects.hash(currentView, viewCells);
    }

    @Unique
    private NetworkCraftingProviders broadenedae$resolveCraftingProviders() {
        IGridNode node = this.networkNode;
        if (node == null && this.host instanceof IActionHost actionHost) {
            node = actionHost.getActionableNode();
        }

        if (node == null || !node.isActive()) {
            return null;
        }

        var grid = node.getGrid();
        if (grid == null) {
            return null;
        }

        var craftingService = grid.getCraftingService();
        if (!(craftingService instanceof CraftingService concreteCraftingService)
                || !(concreteCraftingService instanceof CraftingServiceAccessor accessor)) {
            return null;
        }

        return accessor.broadenedae$getCraftingProviders();
    }

    @Unique
    private void broadenedae$restartCraftablesScan(NetworkCraftingProviders craftingProviders, long modifiedTick,
            int fingerprint) {
        this.broadenedae$cachedCraftablesModifiedTick = modifiedTick;
        this.broadenedae$cachedCraftablesFingerprint = fingerprint;
        this.broadenedae$craftablesCandidateCount = craftingProviders.getCraftableKeys().size()
                + craftingProviders.getEmittableKeys().size();
        this.broadenedae$publishedCraftables = Collections.emptySet();
        this.broadenedae$stagedCraftables.clear();
        this.broadenedae$craftableIterator = craftingProviders.getCraftableKeys().iterator();
        this.broadenedae$emittableIterator = craftingProviders.getEmittableKeys().iterator();
        this.broadenedae$craftablesScanComplete = false;

        int initialBudget = this.broadenedae$craftablesCandidateCount >= BROADENEDAE_STAGED_CRAFTABLES_THRESHOLD
                ? BROADENEDAE_INITIAL_CRAFTABLE_SCAN_BUDGET
                : Integer.MAX_VALUE;
        this.broadenedae$scanCraftables(initialBudget);

        if (this.broadenedae$craftablesCandidateCount >= BROADENEDAE_STAGED_CRAFTABLES_THRESHOLD) {
            BroadenedAeMod.LOGGER.debug(
                    "Staging AE terminal craftables sync candidates={} visibleNow={} fullUpdate={}.",
                    this.broadenedae$craftablesCandidateCount,
                    this.broadenedae$stagedCraftables.size(),
                    this.updateHelper.isFullUpdate());
        }
    }

    @Unique
    private void broadenedae$scanCraftables(int candidateBudget) {
        if (this.broadenedae$craftablesScanComplete) {
            return;
        }

        int visited = 0;
        while (visited < candidateBudget) {
            AEKey next = this.broadenedae$nextCraftableKey();
            if (next == null) {
                this.broadenedae$craftablesScanComplete = true;
                this.broadenedae$publishedCraftables = Set.copyOf(this.broadenedae$stagedCraftables);
                if (this.broadenedae$craftablesCandidateCount >= BROADENEDAE_STAGED_CRAFTABLES_THRESHOLD) {
                    BroadenedAeMod.LOGGER.debug(
                            "Completed staged AE terminal craftables sync candidates={} visible={}.",
                            this.broadenedae$craftablesCandidateCount,
                            this.broadenedae$publishedCraftables.size());
                }
                return;
            }

            visited++;
            if (this.isKeyVisible(next)) {
                this.broadenedae$stagedCraftables.add(next);
            }
        }
    }

    @Unique
    private AEKey broadenedae$nextCraftableKey() {
        while (this.broadenedae$craftableIterator.hasNext()) {
            return this.broadenedae$craftableIterator.next();
        }

        while (this.broadenedae$emittableIterator.hasNext()) {
            return this.broadenedae$emittableIterator.next();
        }

        return null;
    }

    @Unique
    private void broadenedae$resetCraftablesState() {
        this.broadenedae$cachedCraftablesModifiedTick = Long.MIN_VALUE;
        this.broadenedae$cachedCraftablesFingerprint = Integer.MIN_VALUE;
        this.broadenedae$publishedCraftables = Collections.emptySet();
        this.broadenedae$stagedCraftables.clear();
        this.broadenedae$craftableIterator = Collections.emptyIterator();
        this.broadenedae$emittableIterator = Collections.emptyIterator();
        this.broadenedae$craftablesScanComplete = true;
        this.broadenedae$craftablesCandidateCount = 0;
    }
}
