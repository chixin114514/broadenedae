package io.github.ydmq.broadenedae.mixin.compat.gtl;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import org.gtlcore.gtlcore.integration.ae2.AEUtils;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.pattern.AEProcessingPattern;
import com.google.common.collect.BiMap;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.hepdd.gtmthings.common.block.machine.trait.CatalystFluidStackHandler;
import com.hepdd.gtmthings.common.block.machine.trait.CatalystItemStackHandler;
import com.lowdragmc.lowdraglib.misc.FluidTransferList;
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.gtl.GtlPatternBufferRefreshScopeSupport;
import io.github.ydmq.broadenedae.compat.gtl.StablePatternRecipeResolver;
import io.github.ydmq.broadenedae.compat.gtl.StableResolvedPatternDetails;
import io.github.ydmq.broadenedae.compat.gtl.GtlCraftingTelemetry;
import io.github.ydmq.broadenedae.compat.gtl.WildcardRecipeContext;
import io.github.ydmq.broadenedae.compat.gtl.WildcardRecipeContextResolver;
import io.github.ydmq.broadenedae.compat.gtceu.StablePatternMetadata;
import io.github.ydmq.broadenedae.compat.jei.StableRecipeEncodingHelper;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternDetailsExpander;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternPrimaryOutputs;
import io.github.ydmq.broadenedae.core.primaryoutput.SlottedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.WrappedPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.ProcessingPatternDefinitionIo;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternLegalityFilter;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalSlottedPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternCompileService;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine", priority = 500,
        remap = false)
public abstract class GTLPatternBufferPartMachineMixin {
    @Shadow
    private BiMap<IPatternDetails, Integer> patternSlotMap;

    @Shadow
    protected abstract void removeSlotFromGTRecipeCache(int slot);

    @Unique
    private final Map<IPatternDetails, Integer> broadenedae$wildcardSlotMap = new IdentityHashMap<>();

    @Unique
    private final Map<Integer, broadenedae$AssignedWildcardSlot> broadenedae$assignedBackingSlots = new LinkedHashMap<>();

    @Unique
    private int broadenedae$pendingOnlineWildcardRefreshAttempts;

    @Unique
    private boolean broadenedae$runningOnlineWildcardRefresh;

    @Unique
    private boolean broadenedae$bulkRefreshingPatternExposure;

    @Unique
    private boolean broadenedae$pendingNodeRecoveryWildcardRefresh;

    @Unique
    private String broadenedae$refreshOptimizationMachineFingerprint;

    @Unique
    private int broadenedae$lastMachinePatternExposureRefreshTick = Integer.MIN_VALUE;

    // Set by broadenedae$prepareWildcardSlot so the hydrate path can tell whether the slot state was
    // actually mutated, independently of the boolean return value (which means "ready to push").
    @Unique
    private boolean broadenedae$lastPrepareMutated;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void broadenedae$allowWildcardPatterns(IMachineBlockEntity machineBlockEntity, int maxPatternCount, IO io,
            CallbackInfo ci) {
        try {
            var patternInventory = broadenedae$invokeNoArgs("getPatternInventory", ItemStackTransfer.class);
            if (patternInventory != null) {
                patternInventory.setFilter(
                        stack -> AEUtils.PROCESS_FILTER.apply(stack) || UniversalPatternSupport.isWildcardPattern(stack));
            }
        } catch (RuntimeException ignored) {
            BroadenedAeMod.LOGGER.debug("broadenedae: failed to install wildcard pattern filter on GTL pattern buffer init", ignored);
        }
    }

    @Inject(method = "getAvailablePatterns", at = @At("RETURN"), cancellable = true)
    private void broadenedae$expandAvailablePatterns(CallbackInfoReturnable<List<IPatternDetails>> cir) {
        try {
            var originalPatterns = cir.getReturnValue();
            var machine = (org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine) (Object) this;
            var level = broadenedae$invokeNoArgs("getLevel", Level.class);
            var realPatternHelper = broadenedae$invokeNoArgs("getRealPatternHelper", Object.class);
            var patternInventory = broadenedae$invokeNoArgs("getPatternInventory", ItemStackTransfer.class);
            var terminalInventory = broadenedae$invokeNoArgs("getTerminalPatternInventory", InternalInventory.class);
            var internalInventory = broadenedae$invokeNoArgs("getInternalInventory", Object[].class);
            if (level == null || patternInventory == null || terminalInventory == null || internalInventory == null) {
                return;
            }

            boolean hasWildcardPattern = false;
            for (int slot = 0; slot < patternInventory.getSlots(); slot++) {
                if (UniversalPatternSupport.isWildcardPattern(patternInventory.getStackInSlot(slot))) {
                    hasWildcardPattern = true;
                    break;
                }
            }

            if (!hasWildcardPattern) {
                broadenedae$clearAllAssignedBackingSlots(patternInventory, internalInventory);
                this.broadenedae$wildcardSlotMap.clear();
                this.broadenedae$assignedBackingSlots.clear();
                broadenedae$expandOrdinaryPatterns(cir, machine, level, realPatternHelper, terminalInventory);
                return;
            }

            boolean keepByProduct = UniversalPatternSupport.shouldKeepByProduct(broadenedae$getBooleanField("keepByProduct"));
            var slotToExistingPatterns = broadenedae$groupPatternsBySlot(originalPatterns);
            var unmatchedPatterns = broadenedae$collectUnmatchedPatterns(originalPatterns, slotToExistingPatterns);
            var rebuiltPatterns = new ArrayList<IPatternDetails>(originalPatterns == null ? 8 : originalPatterns.size() + 8);
            var freeBackingSlots = broadenedae$collectFreeBackingSlots(patternInventory, internalInventory);
            var newAssignedBackingSlots = new LinkedHashMap<Integer, broadenedae$AssignedWildcardSlot>();
            this.broadenedae$wildcardSlotMap.clear();

            for (int slot = 0; slot < patternInventory.getSlots(); slot++) {
                var patternStack = patternInventory.getStackInSlot(slot);
                if (patternStack.isEmpty()) {
                    continue;
                }

                if (UniversalPatternSupport.isWildcardPattern(patternStack)) {
                    if (WildcardPatternLogic.on(patternStack).getMode() == WildcardPatternMode.CRAFTING) {
                        continue;
                    }

                    var compiled = WildcardPatternCompileService.getOrQueue(level, patternStack, keepByProduct,
                            keepByProduct, "gtl", this,
                            () -> broadenedae$requestMachinePatternExposureRefresh(machine, "wildcard compile"));
                    if (compiled == null) {
                        continue;
                    }

                    var decodedPatterns = compiled.rawPatterns();
                    var representative = broadenedae$findRepresentativePattern(slot, slotToExistingPatterns);
                    var contexts = broadenedae$resolveWildcardRecipeContexts(machine, slot);
                    var filteredPatterns = contexts.isEmpty()
                            ? compiled.visiblePatterns()
                            : UniversalPatternLegalityFilter.filterPatterns(this, slot, patternStack, decodedPatterns,
                                    keepByProduct, "gtl:" + slot, contexts, false, level);
                    if (filteredPatterns.isEmpty() && !decodedPatterns.isEmpty()) {
                        BroadenedAeMod.LOGGER.debug("Wildcard diagnostics slot {}: {}", slot,
                                UniversalPatternLegalityFilter.diagnoseFirstPattern(decodedPatterns, level));
                    }

                    var seenSourcePatterns = new java.util.HashSet<String>();
                    var preferredBackingSlots = broadenedae$collectPreferredBackingSlots(slot, patternInventory);
                    int exposedCount = 0;
                    for (var details : filteredPatterns) {
                        String fingerprint = UniversalPatternLegalityFilter.ioFingerprint(new UniversalSlottedPatternDetails(details, slot));
                        if (!seenSourcePatterns.add(fingerprint)) {
                            continue;
                        }

                        Integer backingSlot = broadenedae$claimBackingSlot(slot, fingerprint, preferredBackingSlots,
                                freeBackingSlots, newAssignedBackingSlots.keySet());
                        if (backingSlot == null) {
                            break;
                    }

                    var exposedDetails = new UniversalSlottedPatternDetails(details, backingSlot,
                            "gtl:" + fingerprint, true);
                    broadenedae$applyExposedGtlScalingState(exposedDetails, details, representative);
                    rebuiltPatterns.add(exposedDetails);
                    this.broadenedae$wildcardSlotMap.put(exposedDetails, backingSlot);
                    newAssignedBackingSlots.put(backingSlot, new broadenedae$AssignedWildcardSlot(slot, fingerprint));
                    exposedCount++;
                }
                    if (filteredPatterns.size() > exposedCount) {
                        BroadenedAeMod.LOGGER.debug(
                                "Wildcard slot {} truncated {} legal patterns to {} because only {} backing slots are available.",
                                slot, filteredPatterns.size(), exposedCount, exposedCount);
                    }
                    continue;
                }

                rebuiltPatterns.addAll(broadenedae$expandOrdinaryPattern(slot, patternStack, level, keepByProduct,
                        realPatternHelper, machine, terminalInventory, slotToExistingPatterns.get(slot)));
            }

            broadenedae$cleanupReleasedBackingSlots(newAssignedBackingSlots, patternInventory, internalInventory);
            this.broadenedae$assignedBackingSlots.clear();
            this.broadenedae$assignedBackingSlots.putAll(newAssignedBackingSlots);
            rebuiltPatterns.addAll(unmatchedPatterns);
            cir.setReturnValue(List.copyOf(rebuiltPatterns));
        } catch (RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn("Skipping GTL pattern buffer expansion fallback.", exception);
        }
    }

    @Inject(method = "getRealPattern", at = @At("RETURN"), cancellable = true)
    private void broadenedae$bindStableRecipe(int slot, ItemStack patternStack,
            CallbackInfoReturnable<IPatternDetails> cir) {
        var patternDetails = cir.getReturnValue();
        if (patternDetails == null || patternStack == null || patternStack.isEmpty()) {
            return;
        }

        var targetRecipeId = StablePatternMetadata.readTargetRecipeId(patternStack);
        if (targetRecipeId == null) {
            return;
        }

        try {
            var machine = (org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine) (Object) this;
            var resolvedRecipe = StablePatternRecipeResolver.resolveRecipe(machine, patternStack, patternDetails);
            if (resolvedRecipe == null) {
                return;
            }

            cir.setReturnValue(new StableResolvedPatternDetails(patternDetails, slot,
                    StableRecipeEncodingHelper.buildOutputArray(resolvedRecipe)));
        } catch (RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to bind stable GTL pattern in slot {} for recipe {}.", slot,
                    targetRecipeId, exception);
        }
    }

    // GTLCore 1.2.3.0 moved pushPattern to MEPatternBufferPartMachineBase; @Inject cannot target inherited
    // methods, so the actual injection lives in GTLPatternBufferPartMachineBaseMixin and forwards here.
    @Unique
    private void broadenedae$onPushPattern(IPatternDetails details, KeyCounter[] inputHolder,
            CallbackInfoReturnable<Boolean> cir) {
        int wildcardSlot = broadenedae$resolveWildcardSlot(details);
        if (wildcardSlot >= 0) {
            broadenedae$pushWildcardPattern(details, inputHolder, cir, wildcardSlot);
            return;
        }

        broadenedae$pushSlottedPattern(details, inputHolder, cir);
    }

    @Inject(method = "onPatternChange", at = @At("TAIL"))
    private void broadenedae$refreshStablePatternExposure(int slot, CallbackInfo ci) {
        if (this.broadenedae$bulkRefreshingPatternExposure) {
            return;
        }

        var machine = (org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine) (Object) this;
        var level = machine.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        broadenedae$refreshStablePatternExposure(machine, serverLevel, slot, "pattern change");
    }

    @Inject(method = "onLoad", at = @At("TAIL"))
    private void broadenedae$refreshStablePatternExposureOnLoad(CallbackInfo ci) {
        var machine = (org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine) (Object) this;
        var level = machine.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        this.broadenedae$pendingNodeRecoveryWildcardRefresh = broadenedae$hasProcessingWildcardPatterns();
        boolean refreshOptimizationBlacklisted = broadenedae$isRefreshOptimizationBlacklisted(machine);
        if (refreshOptimizationBlacklisted || !machine.getMainNode().isOnline()) {
            broadenedae$queueOnlineWildcardProviderRefresh();
        }
        for (int delayTicks : GtlPatternBufferRefreshScopeSupport.deferredRefreshDelays(refreshOptimizationBlacklisted)) {
            broadenedae$schedulePatternExposureRefresh(machine, serverLevel, "load", delayTicks);
        }
    }

    // Forwarded from GTLPatternBufferPartMachineBaseMixin; see broadenedae$onPushPattern header comment.
    @Unique
    private void broadenedae$onMainNodeStateChanged(
            appeng.api.networking.IGridNodeListener.State state, CallbackInfo ci) {
        var machine = (org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine) (Object) this;
        var level = machine.getLevel();
        boolean refreshOptimizationBlacklisted = broadenedae$isRefreshOptimizationBlacklisted(machine);
        if (!(level instanceof ServerLevel serverLevel)
                || !GtlPatternBufferRefreshScopeSupport.shouldScheduleNodeRecoveryRefresh(
                        this.broadenedae$pendingNodeRecoveryWildcardRefresh, machine.getMainNode().isActive(),
                        refreshOptimizationBlacklisted)) {
            return;
        }

        if (!refreshOptimizationBlacklisted) {
            this.broadenedae$pendingNodeRecoveryWildcardRefresh = false;
        }
        if (refreshOptimizationBlacklisted || !machine.getMainNode().isOnline()) {
            broadenedae$queueOnlineWildcardProviderRefresh();
        }
        for (int delayTicks : GtlPatternBufferRefreshScopeSupport.deferredRefreshDelays(refreshOptimizationBlacklisted)) {
            broadenedae$schedulePatternExposureRefresh(machine, serverLevel, "node recovery", delayTicks);
        }
    }

    // Forwarded from GTLPatternBufferPartMachineBaseMixin; see broadenedae$onPushPattern header comment.
    @Unique
    private void broadenedae$onUpdate(CallbackInfo ci) {
        if (this.broadenedae$pendingOnlineWildcardRefreshAttempts <= 0 || this.broadenedae$runningOnlineWildcardRefresh) {
            return;
        }

        var machine = (org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine) (Object) this;
        var level = machine.getLevel();
        if (!(level instanceof ServerLevel serverLevel) || !machine.getMainNode().isOnline()) {
            return;
        }

        this.broadenedae$runningOnlineWildcardRefresh = true;
        try {
            this.broadenedae$pendingOnlineWildcardRefreshAttempts--;
            boolean changed = broadenedae$primeWildcardPatternExposure(machine, serverLevel, "online update");
            if (!changed || !broadenedae$hasProcessingWildcardPatterns()) {
                this.broadenedae$pendingOnlineWildcardRefreshAttempts = 0;
            }
        } finally {
            this.broadenedae$runningOnlineWildcardRefresh = false;
        }
    }

    @Unique
    private void broadenedae$refreshStablePatternExposure(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            ServerLevel serverLevel, int slot, String reason) {
        boolean refreshOptimizationBlacklisted = broadenedae$isRefreshOptimizationBlacklisted(machine);
        boolean shouldRequestRefresh = GtlPatternBufferRefreshScopeSupport.shouldRequestPerSlotRefresh(
                machine.getTerminalPatternInventory(), slot, this.broadenedae$bulkRefreshingPatternExposure,
                refreshOptimizationBlacklisted);
        try {
            var patternInventory = broadenedae$invokeNoArgs("getPatternInventory", ItemStackTransfer.class);
            @SuppressWarnings("unchecked")
            Int2ObjectMap<IPatternDetails> slot2PatternMap = (Int2ObjectMap<IPatternDetails>) broadenedae$getOptionalField(
                    "slot2PatternMap", Int2ObjectMap.class);
            boolean[] hasPatternArray = (boolean[]) broadenedae$getFieldValue(this, "hasPatternArray");
            if (patternInventory != null && slot2PatternMap != null && hasPatternArray != null
                    && slot >= 0 && slot < hasPatternArray.length) {
                var patternStack = patternInventory.getStackInSlot(slot);
                boolean isProcessingWildcard = UniversalPatternSupport.isWildcardPattern(patternStack)
                        && WildcardPatternLogic.on(patternStack).getMode() != WildcardPatternMode.CRAFTING;
                if (isProcessingWildcard) {
                    boolean keepByProduct = UniversalPatternSupport.shouldKeepByProduct(broadenedae$getBooleanField("keepByProduct"));
                    var compiled = WildcardPatternCompileService.getOrQueue(serverLevel, patternStack, keepByProduct,
                            keepByProduct, "gtl", this,
                            () -> broadenedae$requestMachinePatternExposureRefresh(machine, "wildcard compile"));
                    if (compiled == null) {
                        shouldRequestRefresh = true;
                        return;
                    }

                    var contexts = broadenedae$resolveWildcardRecipeContexts(machine, slot);
                    var decodedPatterns = contexts.isEmpty()
                            ? compiled.visiblePatterns()
                            : UniversalPatternLegalityFilter.filterPatterns(this, slot, patternStack,
                                    compiled.rawPatterns(), keepByProduct, "gtl:" + slot, contexts, false, serverLevel);
                    IPatternDetails previousPattern = slot2PatternMap.get(slot);
                    boolean previousPresent = hasPatternArray[slot];
                    IPatternDetails replacementPattern = decodedPatterns.isEmpty()
                            ? null
                            : broadenedae$copyWildcardCompiledPattern(decodedPatterns.get(0), serverLevel);
                    if (replacementPattern != null) {
                        slot2PatternMap.put(slot, replacementPattern);
                        hasPatternArray[slot] = true;
                    } else {
                        slot2PatternMap.remove(slot);
                        hasPatternArray[slot] = false;
                    }
                    boolean slotChanged = previousPresent != hasPatternArray[slot]
                            || (replacementPattern != null && !replacementPattern.equals(previousPattern))
                            || (replacementPattern == null && previousPattern != null);
                    if (slotChanged) {
                        broadenedae$invokeNoArgs(this, "reCalculatePatternSlotMap");
                        broadenedae$setFieldValue(this, "needPatternSync", true);
                    }
                    shouldRequestRefresh = true;
                }
            }
        } catch (RuntimeException ignored) {
            BroadenedAeMod.LOGGER.debug("broadenedae: failed to rebind GTL pattern buffer slot {} for {}", slot, reason,
                    ignored);
        }
        if (shouldRequestRefresh) {
            broadenedae$requestPatternExposureRefresh(machine, slot, reason);
        }
    }

    @Unique
    private void broadenedae$schedulePatternExposureRefresh(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            ServerLevel serverLevel, String reason, int delayTicks) {
        boolean refreshOptimizationBlacklisted = broadenedae$isRefreshOptimizationBlacklisted(machine);
        var server = serverLevel.getServer();
        server.tell(new TickTask(server.getTickCount() + Math.max(1, delayTicks), () -> {
            if (!broadenedae$shouldRunDeferredPatternExposureRefresh(reason, delayTicks,
                    refreshOptimizationBlacklisted)) {
                return;
            }

            var patternInventory = broadenedae$invokeNoArgs("getPatternInventory", ItemStackTransfer.class);
            if (patternInventory == null) {
                return;
            }

            this.broadenedae$bulkRefreshingPatternExposure = true;
            try {
                broadenedae$primeWildcardPatternExposure(machine, serverLevel, reason);

                for (int slot = 0; slot < patternInventory.getSlots(); slot++) {
                    var patternStack = patternInventory.getStackInSlot(slot);
                    if (patternStack == null || patternStack.isEmpty()) {
                        continue;
                    }

                    if (UniversalPatternSupport.isWildcardPattern(patternStack)
                            && WildcardPatternLogic.on(patternStack).getMode() != WildcardPatternMode.CRAFTING) {
                        broadenedae$replayWildcardPatternChange(slot, patternStack, reason);
                        continue;
                    }

                    broadenedae$refreshStablePatternExposure(machine, serverLevel, slot, reason);
                }
            } finally {
                this.broadenedae$bulkRefreshingPatternExposure = false;
            }
        }));
    }

    @Unique
    private boolean broadenedae$primeWildcardPatternExposure(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            ServerLevel serverLevel, String reason) {
        boolean refreshOptimizationBlacklisted = broadenedae$isRefreshOptimizationBlacklisted(machine);
        // Rebuild exposed wildcard variants first so backing slot assignments exist again after load/node recovery.
        machine.getAvailablePatterns();
        boolean changed = broadenedae$hydrateWildcardBackingSlots(machine, serverLevel, reason,
                refreshOptimizationBlacklisted);
        if (changed) {
            if (!refreshOptimizationBlacklisted) {
                broadenedae$requestMachinePatternExposureRefresh(machine, reason);
            }
        }
        if (!refreshOptimizationBlacklisted && machine.getMainNode().isActive()) {
            this.broadenedae$pendingNodeRecoveryWildcardRefresh = false;
        }
        return changed;
    }

    @Unique
    private void broadenedae$queueOnlineWildcardProviderRefresh() {
        if (!broadenedae$hasProcessingWildcardPatterns()) {
            return;
        }
        this.broadenedae$pendingOnlineWildcardRefreshAttempts = Math.max(
                this.broadenedae$pendingOnlineWildcardRefreshAttempts,
                20);
    }

    @Unique
    private boolean broadenedae$hasProcessingWildcardPatterns() {
        try {
            var patternInventory = broadenedae$invokeNoArgs("getPatternInventory", ItemStackTransfer.class);
            if (patternInventory == null) {
                return false;
            }

            for (int slot = 0; slot < patternInventory.getSlots(); slot++) {
                var patternStack = patternInventory.getStackInSlot(slot);
                if (patternStack == null || patternStack.isEmpty()) {
                    continue;
                }
                if (UniversalPatternSupport.isWildcardPattern(patternStack)
                        && WildcardPatternLogic.on(patternStack).getMode() != WildcardPatternMode.CRAFTING) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            BroadenedAeMod.LOGGER.debug("broadenedae: failed to probe GTL pattern buffer for processing wildcard patterns",
                    ignored);
        }
        return false;
    }

    @Unique
    private boolean broadenedae$hydrateWildcardBackingSlots(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            ServerLevel serverLevel, String reason, boolean refreshOptimizationBlacklisted) {
        if (this.broadenedae$assignedBackingSlots.isEmpty()) {
            return false;
        }

        var internalInventory = broadenedae$invokeNoArgs("getInternalInventory", Object[].class);
        if (internalInventory == null) {
            return false;
        }

        boolean changed = false;
        for (var entry : new ArrayList<>(this.broadenedae$assignedBackingSlots.entrySet())) {
            int backingSlot = entry.getKey();
            var assignment = entry.getValue();
            if (!broadenedae$isUsableSlot(machine, backingSlot) || backingSlot >= internalInventory.length
                    || internalInventory[backingSlot] == null) {
                continue;
            }

            var authoritativeDetails = broadenedae$findAssignedWildcardPattern(backingSlot, assignment.sourceSlot(),
                    assignment.fingerprint());
            if (authoritativeDetails == null) {
                continue;
            }

            try {
                broadenedae$prepareWildcardSlot(backingSlot, assignment.sourceSlot(), authoritativeDetails,
                        authoritativeDetails, internalInventory[backingSlot], internalInventory);
                if (broadenedae$lastPrepareMutated) {
                    changed = true;
                    if (refreshOptimizationBlacklisted) {
                        broadenedae$requestPatternExposureRefresh(machine, backingSlot, reason + " wildcard hydrate");
                    }
                }
            } catch (RuntimeException exception) {
                BroadenedAeMod.LOGGER.warn(
                        "Failed to hydrate wildcard backing slot {} from source slot {} after {}.",
                        backingSlot, assignment.sourceSlot(), reason, exception);
            }
        }
        return changed;
    }

    @Unique
    private void broadenedae$replayWildcardPatternChange(int slot, ItemStack patternStack, String reason) {
        if (!UniversalPatternSupport.isWildcardPattern(patternStack)
                || WildcardPatternLogic.on(patternStack).getMode() == WildcardPatternMode.CRAFTING) {
            return;
        }

        try {
            var patternInventory = broadenedae$invokeNoArgs("getPatternInventory", ItemStackTransfer.class);
            if (patternInventory != null) {
                // Re-fire the same inventory change hook that a manual reinsert triggers, so client/UI sync follows.
                patternInventory.onContentsChanged(slot);
            }
            broadenedae$invokeOneArg(this, "onPatternChange", int.class, slot);
            broadenedae$invokeNoArgs(this, "markDirty");
            broadenedae$invokeNoArgs(this, "onChanged");
            broadenedae$invokeNoArgs(this, "scheduleRenderUpdate");
            BroadenedAeMod.LOGGER.debug("Replayed wildcard pattern change after {} for slot {}.", reason, slot);
        } catch (RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to replay wildcard pattern change after {} for slot {}.", reason, slot,
                    exception);
        }
    }

    @Unique
    private void broadenedae$expandOrdinaryPatterns(CallbackInfoReturnable<List<IPatternDetails>> cir,
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine, Level level,
            Object realPatternHelper, InternalInventory terminalInventory) {
        var originalPatterns = cir.getReturnValue();
        var patternsBySlot = broadenedae$groupPatternsBySlot(originalPatterns);
        var expanded = new ArrayList<IPatternDetails>(Math.max(4, terminalInventory.size() * 2));
        for (int slot = 0; slot < terminalInventory.size(); slot++) {
            var patternStack = terminalInventory.getStackInSlot(slot);
            if (patternStack.isEmpty()) {
                continue;
            }

            var fullPattern = broadenedae$processPatternWithCircuit(realPatternHelper, patternStack, level);
            if (fullPattern == null) {
                continue;
            }

            fullPattern = broadenedae$restoreSlotScaling(fullPattern, patternsBySlot.get(slot));
            int[] primaryOutputs = PatternPrimaryOutputs.getPrimaryOutputIndices(patternStack, fullPattern.getOutputs().length);
            var expandedPatterns = PatternDetailsExpander.expandSlotted(fullPattern, slot, primaryOutputs);
            for (var expandedPattern : expandedPatterns) {
                var exposedDetails = broadenedae$buildStableExposedDetails(machine, terminalInventory, expandedPattern);
                if (exposedDetails != null) {
                    expanded.add(exposedDetails);
                }
            }
        }
        cir.setReturnValue(List.copyOf(expanded));
    }

    @Unique
    private List<IPatternDetails> broadenedae$expandOrdinaryPattern(int slotIndex, ItemStack patternStack, Level level,
            boolean keepByProduct, Object realPatternHelper,
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            InternalInventory terminalInventory, List<IPatternDetails> existingPatterns) {
        var fullPattern = broadenedae$processPatternWithCircuit(realPatternHelper, patternStack, level);
        if (fullPattern == null) {
            return existingPatterns == null ? List.of() : existingPatterns;
        }

        fullPattern = broadenedae$restoreSlotScaling(fullPattern, existingPatterns);
        if (!keepByProduct) {
            fullPattern = UniversalPatternSupport.adjustByProduct(fullPattern, level, false);
            if (fullPattern == null) {
                return List.of();
            }
        }

        int[] primaryOutputs = PatternPrimaryOutputs.getPrimaryOutputIndices(patternStack, fullPattern.getOutputs().length);
        var expandedPatterns = PatternDetailsExpander.expandSlotted(fullPattern, slotIndex, primaryOutputs);
        var expanded = new ArrayList<IPatternDetails>(expandedPatterns.size());
        for (var expandedPattern : expandedPatterns) {
            var exposedDetails = broadenedae$buildStableExposedDetails(machine, terminalInventory, expandedPattern);
            if (exposedDetails != null) {
                expanded.add(exposedDetails);
            }
        }
        return expanded;
    }

    @Unique
    private void broadenedae$pushSlottedPattern(IPatternDetails details, KeyCounter[] inputHolder,
            CallbackInfoReturnable<Boolean> cir) {
        int slot = -1;
        IPatternDetails sourceDetails = details;
        if (details instanceof StableResolvedPatternDetails stableDetails) {
            slot = stableDetails.slotIndex();
            sourceDetails = stableDetails.delegate();
            details = stableDetails.delegate();
        }

        if (details instanceof SlottedPatternDetails slottedDetails) {
            slot = slottedDetails.slotIndex();
        }

        Integer mappedSlot = broadenedae$getMappedSlot(sourceDetails);
        if (mappedSlot != null && mappedSlot >= 0) {
            slot = mappedSlot;
        }

        BroadenedAeMod.LOGGER.debug("WPGTL slotted enter slot={} requested={} input={}",
                slot,
                broadenedae$describePatternState(details),
                broadenedae$describeInputHolder(inputHolder));

        var machine = (org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine) (Object) this;
        if (!machine.getMainNode().isActive()) {
            BroadenedAeMod.LOGGER.debug("WPGTL slotted inactive slot={} requested={}", slot,
                    broadenedae$describePatternState(details));
            cir.setReturnValue(false);
            return;
        }

        if (!broadenedae$isUsableSlot(machine, slot)) {
            if (!(details instanceof SlottedPatternDetails)) {
                return;
            }
            BroadenedAeMod.LOGGER.debug("WPGTL slotted unusable slot={} requested={}", slot,
                    broadenedae$describePatternState(details));
            cir.setReturnValue(false);
            return;
        }

        var patternStack = machine.getTerminalPatternInventory().getStackInSlot(slot);
        if (patternStack == null || patternStack.isEmpty()) {
            BroadenedAeMod.LOGGER.debug("WPGTL slotted emptyStack slot={} requested={}", slot,
                    broadenedae$describePatternState(details));
            cir.setReturnValue(false);
            return;
        }

        var resolvedRecipe = StablePatternRecipeResolver.resolveRecipe(machine, patternStack, sourceDetails);
        if (resolvedRecipe != null) {
            broadenedae$bindSlotRecipe(machine, slot, resolvedRecipe, "push");
            broadenedae$requestPatternExposureRefresh(machine, slot, "stable push rebind");
        } else if (StablePatternMetadata.readTargetRecipeId(patternStack) != null) {
            BroadenedAeMod.LOGGER.warn(
                    "Stable pattern in slot {} could not be rebound at push time. Skipping push to avoid wrong recipe.",
                    slot);
            cir.setReturnValue(false);
            return;
        }

        if (!(details instanceof SlottedPatternDetails slottedDetails)) {
            return;
        }

        try {
            var mainNode = broadenedae$invokeNoArgs("getMainNode", IManagedGridNode.class);
            if (!mainNode.isActive()) {
                BroadenedAeMod.LOGGER.debug("WPGTL slotted mainNodeInactive slot={} requested={}", slot,
                        broadenedae$describePatternState(details));
                cir.setReturnValue(false);
                return;
            }

            var internalInventory = broadenedae$invokeNoArgs("getInternalInventory", Object[].class);
            int slotIndex = slottedDetails.slotIndex();
            if (slotIndex < 0 || slotIndex >= internalInventory.length || internalInventory[slotIndex] == null) {
                BroadenedAeMod.LOGGER.debug("WPGTL slotted missingInternal slot={} requested={}", slotIndex,
                        broadenedae$describePatternState(details));
                cir.setReturnValue(false);
                return;
            }

            Method pushPattern = broadenedae$findMethod(internalInventory[slotIndex].getClass(), "pushPattern",
                    KeyCounter[].class);
            Object result = pushPattern.invoke(internalInventory[slotIndex], (Object) inputHolder);
            BroadenedAeMod.LOGGER.debug("WPGTL slotted pushResult slot={} requested={} pushed={}",
                    slotIndex,
                    broadenedae$describePatternState(details),
                    !(result instanceof Boolean bool) || bool);
            cir.setReturnValue(!(result instanceof Boolean bool) || bool);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException | RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to push GTL slotted pattern {}.",
                    PatternDetailsExpander.describePattern(sourceDetails), exception);
            cir.setReturnValue(false);
        }
    }

    @Unique
    private void broadenedae$pushWildcardPattern(IPatternDetails details, KeyCounter[] inputHolder,
            CallbackInfoReturnable<Boolean> cir, int slotIndex) {
        try {
            var mainNode = broadenedae$invokeNoArgs("getMainNode", IManagedGridNode.class);
            if (!mainNode.isActive()) {
                BroadenedAeMod.LOGGER.debug("WPGTL inactive slot={} requested={}", slotIndex,
                        broadenedae$describePatternState(details));
                cir.setReturnValue(false);
                return;
            }

            var internalInventory = broadenedae$invokeNoArgs("getInternalInventory", Object[].class);
            if (slotIndex >= internalInventory.length) {
                BroadenedAeMod.LOGGER.debug("WPGTL invalidSlot slot={} inventoryLength={} requested={}", slotIndex,
                        internalInventory.length, broadenedae$describePatternState(details));
                cir.setReturnValue(false);
                return;
            }

            int sourceSlot = broadenedae$resolveWildcardSourceSlot(slotIndex);
            IPatternDetails authoritativeDetails = broadenedae$findAuthoritativeWildcardPattern(slotIndex, details);
            BroadenedAeMod.LOGGER.debug("WPGTL enter backingSlot={} sourceSlot={} requested={} authoritative={} input={}",
                    slotIndex, sourceSlot, broadenedae$describePatternState(details),
                    broadenedae$describePatternState(authoritativeDetails), broadenedae$describeInputHolder(inputHolder));
            if (!broadenedae$prepareWildcardSlot(slotIndex, sourceSlot, details, authoritativeDetails,
                    internalInventory[slotIndex], internalInventory)) {
                BroadenedAeMod.LOGGER.debug("WPGTL prepareFailed backingSlot={} sourceSlot={} requested={} authoritative={}",
                        slotIndex, sourceSlot, broadenedae$describePatternState(details),
                        broadenedae$describePatternState(authoritativeDetails));
                cir.setReturnValue(false);
                return;
            }

            @SuppressWarnings("unchecked")
            Int2ObjectMap<IPatternDetails> slot2PatternMap = (Int2ObjectMap<IPatternDetails>) broadenedae$getOptionalField(
                    "slot2PatternMap", Int2ObjectMap.class);
            if (slot2PatternMap == null) {
                BroadenedAeMod.LOGGER.debug("WPGTL missingSlotMap backingSlot={} requested={}", slotIndex,
                        broadenedae$describePatternState(details));
                cir.setReturnValue(false);
                return;
            }

            IPatternDetails activePattern = slot2PatternMap.get(slotIndex);
            if (activePattern == null) {
                BroadenedAeMod.LOGGER.debug("WPGTL missingActive backingSlot={} requested={}", slotIndex,
                        broadenedae$describePatternState(details));
                cir.setReturnValue(false);
                return;
            }

            KeyCounter[] scaledInputHolder = broadenedae$scaleInputHolderForExecution(activePattern, inputHolder);
            GtlCraftingTelemetry.recordPush(activePattern, scaledInputHolder);
            BroadenedAeMod.LOGGER.debug("WPGTL prepared backingSlot={} active={} scaledInput={}", slotIndex,
                    broadenedae$describePatternState(activePattern),
                    broadenedae$describeInputHolder(scaledInputHolder));
            boolean pushed = broadenedae$pushPreparedSlot(internalInventory[slotIndex], scaledInputHolder);
            BroadenedAeMod.LOGGER.debug("WPGTL pushResult backingSlot={} pushed={} active={} scaledInput={}", slotIndex,
                    pushed, broadenedae$describePatternState(activePattern),
                    broadenedae$describeInputHolder(scaledInputHolder));
            cir.setReturnValue(pushed);
        } catch (RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to push GTL wildcard pattern {}.",
                    UniversalPatternLegalityFilter.ioFingerprint(details), exception);
            cir.setReturnValue(false);
        }
    }

    @Unique
    private boolean broadenedae$pushPreparedSlot(Object internalSlot, KeyCounter[] scaledInputHolder) {
        try {
            Method pushPatternMethod = broadenedae$findMethod(internalSlot.getClass(), "pushPattern", KeyCounter[].class);
            Object result = pushPatternMethod.invoke(internalSlot, (Object) scaledInputHolder);
            return result instanceof Boolean bool ? bool : true;
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to invoke GTL internal slot pushPattern", exception);
        }
    }

    @Unique
    private int broadenedae$resolveWildcardSlot(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern.slotIndex();
            }

            Integer direct = broadenedae$findCompatibleWildcardSlot(current);
            if (direct != null) {
                return direct;
            }

            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }

            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }

            break;
        }

        return -1;
    }

    @Unique
    private Integer broadenedae$findCompatibleWildcardSlot(IPatternDetails details) {
        if (details == null) {
            return null;
        }

        Integer direct = this.broadenedae$wildcardSlotMap.get(details);
        if (direct != null) {
            return direct;
        }

        Integer matchedSlot = null;
        for (var entry : this.broadenedae$wildcardSlotMap.entrySet()) {
            if (!broadenedae$matchesPatternKey(entry.getKey(), details)) {
                continue;
            }
            if (matchedSlot != null && matchedSlot.intValue() != entry.getValue().intValue()) {
                return null;
            }
            matchedSlot = entry.getValue();
        }
        return matchedSlot;
    }

    @Unique
    private static boolean broadenedae$matchesPatternKey(IPatternDetails left, IPatternDetails right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }

        Integer leftSlot = broadenedae$getWildcardSlot(left);
        Integer rightSlot = broadenedae$getWildcardSlot(right);
        if (leftSlot != null || rightSlot != null) {
            if (leftSlot == null || rightSlot == null || leftSlot.intValue() != rightSlot.intValue()) {
                return false;
            }
        }

        String leftVariantKey = broadenedae$getVariantKey(left);
        String rightVariantKey = broadenedae$getVariantKey(right);
        if (leftVariantKey != null || rightVariantKey != null) {
            if (leftVariantKey == null || rightVariantKey == null || !leftVariantKey.equals(rightVariantKey)) {
                return false;
            }
        }

        var canonicalLeft = broadenedae$canonicalPatternForLookup(left);
        var canonicalRight = broadenedae$canonicalPatternForLookup(right);
        return canonicalLeft == canonicalRight || canonicalLeft.equals(canonicalRight)
                || canonicalRight.equals(canonicalLeft);
    }

    @Unique
    private static Integer broadenedae$getWildcardSlot(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern.slotIndex();
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }
            break;
        }
        return null;
    }

    @Unique
    private static String broadenedae$getVariantKey(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern.variantKey();
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }
            break;
        }
        return null;
    }

    @Unique
    private static IPatternDetails broadenedae$canonicalPatternForLookup(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (current instanceof UniversalPatternDetails universalPattern) {
                current = universalPattern.delegate();
                continue;
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }
            return current;
        }
        return details;
    }

    @Unique
    private IPatternDetails broadenedae$findAuthoritativeWildcardPattern(int slotIndex, IPatternDetails requestedDetails) {
        for (var entry : this.broadenedae$wildcardSlotMap.entrySet()) {
            if (entry.getValue() == null || entry.getValue().intValue() != slotIndex) {
                continue;
            }

            IPatternDetails candidate = entry.getKey();
            if (broadenedae$matchesPatternKey(candidate, requestedDetails)) {
                return candidate;
            }
        }
        return null;
    }

    @Unique
    private IPatternDetails broadenedae$findAssignedWildcardPattern(int backingSlot, int sourceSlot, String fingerprint) {
        for (var entry : this.broadenedae$wildcardSlotMap.entrySet()) {
            if (entry.getValue() == null || entry.getValue().intValue() != backingSlot) {
                continue;
            }

            var candidate = entry.getKey();
            String candidateFingerprint = UniversalPatternLegalityFilter
                    .ioFingerprint(new UniversalSlottedPatternDetails(broadenedae$unwrapWildcardPattern(candidate),
                            sourceSlot));
            if (fingerprint.equals(candidateFingerprint)) {
                return candidate;
            }
        }
        return null;
    }

    @Unique
    private void broadenedae$applyExposedGtlScalingState(IPatternDetails exposedDetails, IPatternDetails sourceDetails,
            IPatternDetails representative) {
        var canonical = broadenedae$canonicalPatternForLookup(sourceDetails);
        if (!(canonical instanceof AEProcessingPattern processingPattern)) {
            return;
        }

        boolean holderAllowsScaling = UniversalPatternScalingSupport.providerAllowsScaling(this);
        int holderLimit = holderAllowsScaling ? UniversalPatternScalingSupport.getProviderScalingLimit(this) : 0;
        if (holderAllowsScaling) {
            UniversalPatternScalingSupport.setScalingState(exposedDetails, true,
                    UniversalPatternScalingSupport.computeProviderMultiplier(processingPattern, holderLimit));
            return;
        }

        if (representative != null && UniversalPatternScalingSupport.allowsScaling(representative)) {
            UniversalPatternScalingSupport.setScalingState(exposedDetails, true,
                    UniversalPatternScalingSupport.getScalingLimit(representative));
            return;
        }

        UniversalPatternScalingSupport.setScalingState(exposedDetails, true, 0);
    }

    @Unique
    private int broadenedae$resolveWildcardSourceSlot(int slotIndex) {
        var assignment = this.broadenedae$assignedBackingSlots.get(slotIndex);
        return assignment != null ? assignment.sourceSlot() : slotIndex;
    }

    @Unique
    private List<WildcardRecipeContext> broadenedae$resolveWildcardRecipeContexts(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            int sourceSlot) {
        if (machine == null) {
            return List.of();
        }

        var extraItems = new ArrayList<ItemStack>();
        extraItems.addAll(broadenedae$collectSlotCatalystItems(sourceSlot));
        var extraFluids = new ArrayList<FluidStack>();
        extraFluids.addAll(broadenedae$collectSlotCatalystFluids(sourceSlot));
        return WildcardRecipeContextResolver.resolveForPatternBuffer(machine.getControllers(), extraItems, extraFluids);
    }

    @Unique
    private List<ItemStack> broadenedae$collectSlotCatalystItems(int slotIndex) {
        Object rawCatalystItems = broadenedae$getFieldValue(this, "catalystItems");
        if (!(rawCatalystItems instanceof ItemStackTransfer[] catalystItems) || slotIndex < 0
                || slotIndex >= catalystItems.length) {
            return List.of();
        }
        return broadenedae$collectTransferItems(catalystItems[slotIndex]);
    }

    @Unique
    private List<FluidStack> broadenedae$collectSlotCatalystFluids(int slotIndex) {
        Object rawCatalystFluids = broadenedae$getFieldValue(this, "catalystFluids");
        if (!(rawCatalystFluids instanceof FluidTransferList[] catalystFluids) || slotIndex < 0
                || slotIndex >= catalystFluids.length) {
            return List.of();
        }
        return broadenedae$collectTransferFluids(catalystFluids[slotIndex]);
    }

    @Unique
    private boolean broadenedae$syncBackingSlotCatalysts(int backingSlot, int sourceSlot, Object[] internalInventory) {
        boolean changed = broadenedae$copyItemCatalysts(backingSlot, sourceSlot);
        changed |= broadenedae$copyFluidCatalysts(backingSlot, sourceSlot);
        broadenedae$invokeOneArg(this, "reCalculateCatalystItemMap", int.class, backingSlot);
        broadenedae$invokeOneArg(this, "reCalculateCatalystFluidMap", int.class, backingSlot);
        if (backingSlot >= 0 && backingSlot < internalInventory.length) {
            Object callback = broadenedae$getFieldValue(internalInventory[backingSlot], "onContentsChanged");
            if (callback instanceof Runnable onContentsChanged) {
                onContentsChanged.run();
            }
        }
        return changed;
    }

    @Unique
    private boolean broadenedae$copyItemCatalysts(int backingSlot, int sourceSlot) {
        Object rawCatalystItems = broadenedae$getFieldValue(this, "catalystItems");
        if (!(rawCatalystItems instanceof ItemStackTransfer[] catalystItems) || backingSlot < 0
                || backingSlot >= catalystItems.length) {
            return false;
        }

        ItemStackTransfer target = catalystItems[backingSlot];
        if (target == null) {
            return false;
        }
        boolean changed = false;
        if (sourceSlot < 0 || sourceSlot >= catalystItems.length) {
            for (int slot = 0; slot < target.getSlots(); slot++) {
                var current = target.getStackInSlot(slot);
                if (!current.isEmpty()) {
                    target.setStackInSlot(slot, ItemStack.EMPTY);
                    changed = true;
                }
            }
            return changed;
        }

        ItemStackTransfer source = catalystItems[sourceSlot];
        if (source == null) {
            for (int slot = 0; slot < target.getSlots(); slot++) {
                var current = target.getStackInSlot(slot);
                if (!current.isEmpty()) {
                    target.setStackInSlot(slot, ItemStack.EMPTY);
                    changed = true;
                }
            }
            return changed;
        }

        int slots = target.getSlots();
        for (int slot = 0; slot < slots; slot++) {
            ItemStack current = target.getStackInSlot(slot);
            ItemStack copied = slot < source.getSlots() ? source.getStackInSlot(slot).copy() : ItemStack.EMPTY;
            if (!broadenedae$sameItemStack(current, copied)) {
                target.setStackInSlot(slot, copied);
                changed = true;
            }
        }
        return changed;
    }

    @Unique
    private boolean broadenedae$copyFluidCatalysts(int backingSlot, int sourceSlot) {
        Object rawCatalystFluids = broadenedae$getFieldValue(this, "catalystFluids");
        if (!(rawCatalystFluids instanceof FluidTransferList[] catalystFluids) || backingSlot < 0
                || backingSlot >= catalystFluids.length) {
            return false;
        }

        FluidTransferList target = catalystFluids[backingSlot];
        if (target == null) {
            return false;
        }
        boolean changed = false;
        if (sourceSlot < 0 || sourceSlot >= catalystFluids.length) {
            for (int tank = 0; tank < target.getTanks(); tank++) {
                var current = target.getFluidInTank(tank);
                if (!current.isEmpty()) {
                    target.setFluidInTank(tank, FluidStack.empty());
                    changed = true;
                }
            }
            return changed;
        }

        FluidTransferList source = catalystFluids[sourceSlot];
        if (source == null) {
            for (int tank = 0; tank < target.getTanks(); tank++) {
                var current = target.getFluidInTank(tank);
                if (!current.isEmpty()) {
                    target.setFluidInTank(tank, FluidStack.empty());
                    changed = true;
                }
            }
            return changed;
        }

        int tanks = target.getTanks();
        for (int tank = 0; tank < tanks; tank++) {
            FluidStack current = target.getFluidInTank(tank);
            FluidStack copied = tank < source.getTanks() ? source.getFluidInTank(tank).copy() : FluidStack.empty();
            if (!broadenedae$sameFluidStack(current, copied)) {
                target.setFluidInTank(tank, copied);
                changed = true;
            }
        }
        return changed;
    }

    @Unique
    private List<ItemStack> broadenedae$collectTransferItems(ItemStackTransfer transfer) {
        if (transfer == null) {
            return List.of();
        }

        var stacks = new ArrayList<ItemStack>();
        for (int slot = 0; slot < transfer.getSlots(); slot++) {
            var stack = transfer.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                stacks.add(stack.copy());
            }
        }
        return stacks;
    }

    @Unique
    private List<FluidStack> broadenedae$collectTransferFluids(FluidTransferList transfer) {
        if (transfer == null) {
            return List.of();
        }

        var stacks = new ArrayList<FluidStack>();
        for (int tank = 0; tank < transfer.getTanks(); tank++) {
            var stack = transfer.getFluidInTank(tank);
            if (!stack.isEmpty()) {
                stacks.add(stack.copy());
            }
        }
        return stacks;
    }

    @Unique
    private List<ItemStack> broadenedae$collectExtraItems(NotifiableItemStackHandler sharedCircuitInventory,
            CatalystItemStackHandler sharedCatalystInventory) {
        var stacks = new ArrayList<ItemStack>();
        if (sharedCircuitInventory != null) {
            for (int slot = 0; slot < sharedCircuitInventory.getSlots(); slot++) {
                var stack = sharedCircuitInventory.getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    stacks.add(stack.copy());
                }
            }
        }
        if (sharedCatalystInventory != null) {
            for (int slot = 0; slot < sharedCatalystInventory.getSlots(); slot++) {
                var stack = sharedCatalystInventory.getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    stacks.add(stack.copy());
                }
            }
        }
        return stacks;
    }

    @Unique
    private List<FluidStack> broadenedae$collectExtraFluids(CatalystFluidStackHandler sharedCatalystTank) {
        var stacks = new ArrayList<FluidStack>();
        if (sharedCatalystTank == null) {
            return stacks;
        }
        for (int tank = 0; tank < sharedCatalystTank.getTanks(); tank++) {
            var stack = sharedCatalystTank.getFluidInTank(tank);
            if (!stack.isEmpty()) {
                stacks.add(stack.copy());
            }
        }
        return stacks;
    }

    @Unique
    private boolean broadenedae$prepareWildcardSlot(int slotIndex, int sourceSlot, IPatternDetails requestedDetails,
           IPatternDetails authoritativeDetails, Object internalSlot, Object[] internalInventory) {
        broadenedae$lastPrepareMutated = false;
        var level = broadenedae$invokeNoArgs("getLevel", Level.class);
        if (level == null) {
            return false;
        }

        var canonicalRequested = broadenedae$unwrapWildcardPattern(requestedDetails);
        var canonicalAuthoritative = authoritativeDetails != null
                ? broadenedae$unwrapWildcardPattern(authoritativeDetails)
                : canonicalRequested;
        var assignment = this.broadenedae$assignedBackingSlots.get(slotIndex);
        if (assignment != null && requestedDetails != null) {
            String fingerprint = UniversalPatternLegalityFilter
                    .ioFingerprint(new UniversalSlottedPatternDetails(canonicalAuthoritative, sourceSlot));
            if (!assignment.fingerprint().equals(fingerprint)) {
                return false;
            }
        }
        var encodedPattern = broadenedae$encodePattern(canonicalAuthoritative);
        if (encodedPattern.isEmpty()) {
            return false;
        }

        boolean keepByProduct = UniversalPatternSupport.shouldKeepByProduct(broadenedae$getBooleanField("keepByProduct"));
        Object cacheManager = broadenedae$getFieldValue(internalSlot, "cacheManager");
        int[] requestedCircuit = new int[] { -1 };
        IPatternDetails realPattern = broadenedae$processPatternWithCircuit(encodedPattern, level, keepByProduct,
                circuit -> requestedCircuit[0] = circuit);
        if (realPattern == null) {
            return false;
        }
        realPattern = PatternDetailsExpander.restoreRequestedScaling(requestedDetails, realPattern);
        PatternDetailsExpander.copyScalingState(requestedDetails, realPattern);

        @SuppressWarnings("unchecked")
        Int2ObjectMap<IPatternDetails> slot2PatternMap = (Int2ObjectMap<IPatternDetails>) broadenedae$getOptionalField(
                "slot2PatternMap", Int2ObjectMap.class);
        if (slot2PatternMap == null) {
            return false;
        }

        IPatternDetails currentPattern = slot2PatternMap.get(slotIndex);
        int currentCircuit = broadenedae$getCircuitCache(cacheManager);
        boolean patternChanged = currentPattern == null || !currentPattern.equals(realPattern);
        boolean circuitChanged = currentCircuit != requestedCircuit[0];
        boolean catalystsChanged = broadenedae$syncBackingSlotCatalysts(slotIndex, sourceSlot, internalInventory);
        if (!patternChanged && !circuitChanged && !catalystsChanged) {
            // Slot is already bound to the requested pattern/circuit/catalysts; nothing to re-prepare,
            // so the caller may proceed to push with the existing active pattern. Returning false here
            // would make the caller abandon the push, so only the first one or two orders per placement
            // would dispatch and every subsequent order would stall until the pattern is removed/replaced.
            return true;
        }
        if (patternChanged || circuitChanged) {
            broadenedae$invokeNoArgs(cacheManager, "clearAllCaches");
            if (requestedCircuit[0] >= 0) {
                broadenedae$invokeOneArg(cacheManager, "setCircuitCache", int.class, requestedCircuit[0]);
            }
           broadenedae$invokeOneArg(this, "removeSlotFromGTRecipeCache", int.class, slotIndex);
            broadenedae$refundSlot(internalSlot);
            broadenedae$refundPatternBufferToGrid();
        }

        broadenedae$lastPrepareMutated = true;
        slot2PatternMap.put(slotIndex, realPattern);
        boolean[] hasPatternArray = (boolean[]) broadenedae$getFieldValue(this, "hasPatternArray");
        hasPatternArray[slotIndex] = true;
        broadenedae$invokeNoArgs(this, "reCalculatePatternSlotMap");
        broadenedae$setFieldValue(this, "needPatternSync", true);
        return true;
    }

    @Unique
    private void broadenedae$refundPatternBufferToGrid() {
        Object buffer = broadenedae$getFieldValue(this, "buffer");
        Object actionSource = broadenedae$getFieldValue(this, "actionSource");
        var mainNode = broadenedae$invokeNoArgs("getMainNode", IManagedGridNode.class);
        if (mainNode != null && mainNode.getGrid() != null && buffer != null && actionSource != null) {
            @SuppressWarnings("unchecked")
            var keyBuffer = (Object2LongMap<AEKey>) buffer;
            AEUtils.reFunds(keyBuffer, mainNode.getGrid(), (IActionSource) actionSource);
        }
    }

    @Unique
    private IPatternDetails broadenedae$processPatternWithCircuit(ItemStack encodedPattern, Level level,
            boolean keepByProduct, Consumer<Integer> circuitConsumer) {
        try {
            Object helper = broadenedae$invokeNoArgs("getRealPatternHelper", Object.class);
            Method method = helper.getClass().getMethod("processPatternWithCircuit", ItemStack.class, Consumer.class,
                    Level.class, boolean.class);
            return (IPatternDetails) method.invoke(helper, encodedPattern, circuitConsumer, level, keepByProduct);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to normalize wildcard pattern for GTL slot", exception);
        }
    }

    @Unique
    private static IPatternDetails broadenedae$copyWildcardCompiledPattern(IPatternDetails details, Level level) {
        if (details == null || level == null) {
            return details;
        }
        ItemStack encodedPattern = broadenedae$encodePattern(broadenedae$unwrapWildcardPattern(details));
        if (encodedPattern.isEmpty()) {
            return details;
        }
        IPatternDetails decoded = PatternDetailsHelper.decodePattern(encodedPattern, level);
        return decoded == null ? details : decoded;
    }

    @Unique
    private static ItemStack broadenedae$encodePattern(IPatternDetails details) {
        if (details instanceof AEProcessingPattern processingPattern) {
            return PatternDetailsHelper.encodeProcessingPattern(ProcessingPatternDefinitionIo.inputs(processingPattern),
                    ProcessingPatternDefinitionIo.outputs(processingPattern));
        }
        return details == null || details.getDefinition() == null ? ItemStack.EMPTY : details.getDefinition().toStack(1);
    }

    @Unique
    private static IPatternDetails broadenedae$unwrapWildcardPattern(IPatternDetails details) {
        IPatternDetails current = PatternDetailsExpander.unwrap(details);
        while (true) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (current instanceof UniversalPatternDetails universalPattern) {
                current = universalPattern.delegate();
                continue;
            }
            return current;
        }
    }

    @Unique
    private static int broadenedae$getCircuitCache(Object cacheManager) {
        try {
            Method method = broadenedae$findMethod(cacheManager.getClass(), "getCircuitCache");
            return (Integer) method.invoke(cacheManager);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to read GTL slot circuit cache", exception);
        }
    }

    @Unique
    private static KeyCounter[] broadenedae$scaleInputHolderForExecution(IPatternDetails details,
            KeyCounter[] inputHolder) {
        // ExecutingCraftingJob task rewriting already turns batched requests into scaled patterns,
        // so AE2 extracts scaled inputs before GTL sees the holder. Multiplying again squares dispatch.
        return inputHolder;
    }

    @Unique
    private static long broadenedae$getRequestedMultiplier(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                return UniversalPatternScalingSupport.getRequestedMultiplier(current);
            }
            if (current instanceof StableResolvedPatternDetails stableResolvedPattern) {
                current = stableResolvedPattern.delegate();
                continue;
            }
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (current instanceof SlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (current instanceof WrappedPatternDetails wrappedPattern) {
                current = wrappedPattern.delegate();
                continue;
            }
            break;
        }
        return 1L;
    }

    @Unique
    private static String broadenedae$describePatternState(IPatternDetails details) {
        if (details == null) {
            return "null";
        }
        return details.getClass().getSimpleName()
                + "{slot=" + broadenedae$getWildcardSlot(details)
                + ",variant=" + broadenedae$getVariantKey(details)
                + ",allowScaling=" + UniversalPatternScalingSupport.allowsScaling(details)
                + ",limit=" + UniversalPatternScalingSupport.getScalingLimit(details)
                + ",reqMult=" + broadenedae$getRequestedMultiplier(details)
                + ",base=" + broadenedae$canonicalPatternForLookup(details).getClass().getSimpleName()
                + ",fp=" + UniversalPatternLegalityFilter.ioFingerprint(details)
                + "}";
    }

    @Unique
    private static String broadenedae$describeInputHolder(KeyCounter[] inputHolder) {
        if (inputHolder == null) {
            return "null";
        }
        var parts = new ArrayList<String>();
        for (int slot = 0; slot < inputHolder.length; slot++) {
            var counter = inputHolder[slot];
            if (counter == null || counter.isEmpty()) {
                continue;
            }
            parts.add(slot + ":keys=" + counter.size());
        }
        return parts.isEmpty() ? "[]" : parts.toString();
    }

    @Unique
    private IPatternDetails broadenedae$findRepresentativePattern(int slot, Map<Integer, List<IPatternDetails>> slotToExistingPatterns) {
        var candidates = slotToExistingPatterns.get(slot);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }

        for (var candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            var canonical = broadenedae$canonicalPatternForLookup(candidate);
            if (canonical == null || broadenedae$looksLikeEncodedWildcardPattern(canonical)) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    @Unique
    private static boolean broadenedae$looksLikeEncodedWildcardPattern(IPatternDetails details) {
        if (details == null || details.getDefinition() == null) {
            return false;
        }
        return UniversalPatternSupport.isWildcardPattern(details.getDefinition().toStack());
    }

    @Unique
    private Map<Integer, List<IPatternDetails>> broadenedae$groupPatternsBySlot(List<IPatternDetails> patterns) {
        var grouped = new LinkedHashMap<Integer, List<IPatternDetails>>();
        if (patterns == null || patterns.isEmpty()) {
            return grouped;
        }

        for (var pattern : patterns) {
            int slotIndex = broadenedae$resolveSlot(pattern);
            if (slotIndex < 0) {
                continue;
            }
            grouped.computeIfAbsent(slotIndex, ignored -> new ArrayList<>()).add(pattern);
        }
        return grouped;
    }

    @Unique
    private static List<IPatternDetails> broadenedae$collectUnmatchedPatterns(List<IPatternDetails> patterns,
            Map<Integer, List<IPatternDetails>> grouped) {
        if (patterns == null || patterns.isEmpty()) {
            return List.of();
        }

        var matched = java.util.Collections.newSetFromMap(new IdentityHashMap<IPatternDetails, Boolean>());
        for (var groupedPatterns : grouped.values()) {
            matched.addAll(groupedPatterns);
        }

        var unmatched = new ArrayList<IPatternDetails>();
        for (var pattern : patterns) {
            if (!matched.contains(pattern)) {
                unmatched.add(pattern);
            }
        }
        return unmatched;
    }

    @Unique
    private List<Integer> broadenedae$collectFreeBackingSlots(ItemStackTransfer patternInventory, Object[] internalInventory) {
        var freeSlots = new ArrayList<Integer>();
        for (int slot = 0; slot < patternInventory.getSlots(); slot++) {
            if (!patternInventory.getStackInSlot(slot).isEmpty()) {
                continue;
            }
            if (broadenedae$isInternalSlotActive(internalInventory[slot])) {
                continue;
            }
            freeSlots.add(slot);
        }
        return freeSlots;
    }

    @Unique
    private Map<String, Integer> broadenedae$collectPreferredBackingSlots(int sourceSlot, ItemStackTransfer patternInventory) {
        var preferred = new LinkedHashMap<String, Integer>();
        for (var entry : this.broadenedae$assignedBackingSlots.entrySet()) {
            int backingSlot = entry.getKey();
            var assignment = entry.getValue();
            if (assignment.sourceSlot() != sourceSlot) {
                continue;
            }
            if (backingSlot != sourceSlot) {
                var slotStack = patternInventory.getStackInSlot(backingSlot);
                if (!slotStack.isEmpty()) {
                    continue;
                }
            }
            preferred.putIfAbsent(assignment.fingerprint(), backingSlot);
        }
        return preferred;
    }

    @Unique
    private Integer broadenedae$claimBackingSlot(int sourceSlot, String fingerprint,
            Map<String, Integer> preferredBackingSlots, List<Integer> freeBackingSlots, Set<Integer> assignedSlots) {
        Integer preferred = preferredBackingSlots.remove(fingerprint);
        if (preferred != null && !assignedSlots.contains(preferred)) {
            freeBackingSlots.remove(preferred);
            return preferred;
        }
        if (!assignedSlots.contains(sourceSlot)) {
            return sourceSlot;
        }
        if (freeBackingSlots.isEmpty()) {
            return null;
        }
        return freeBackingSlots.remove(0);
    }

    @Unique
    private void broadenedae$clearAllAssignedBackingSlots(ItemStackTransfer patternInventory, Object[] internalInventory) {
        @SuppressWarnings("unchecked")
        Int2ObjectMap<IPatternDetails> slot2PatternMap = (Int2ObjectMap<IPatternDetails>) broadenedae$getOptionalField(
                "slot2PatternMap", Int2ObjectMap.class);
        if (slot2PatternMap == null) {
            return;
        }

        boolean[] hasPatternArray = (boolean[]) broadenedae$getFieldValue(this, "hasPatternArray");
        boolean changed = false;
        for (var entry : this.broadenedae$assignedBackingSlots.entrySet()) {
            int backingSlot = entry.getKey();
            var slotStack = patternInventory.getStackInSlot(backingSlot);
            if (!slotStack.isEmpty() && !UniversalPatternSupport.isWildcardPattern(slotStack)) {
                continue;
            }
            changed |= broadenedae$clearBackingSlot(backingSlot, internalInventory[backingSlot], slot2PatternMap,
                    hasPatternArray);
        }

        if (changed) {
            broadenedae$invokeNoArgs(this, "reCalculatePatternSlotMap");
            broadenedae$setFieldValue(this, "needPatternSync", true);
        }
    }

    @Unique
    private void broadenedae$cleanupReleasedBackingSlots(
            Map<Integer, broadenedae$AssignedWildcardSlot> newAssignedBackingSlots, ItemStackTransfer patternInventory,
            Object[] internalInventory) {
        @SuppressWarnings("unchecked")
        Int2ObjectMap<IPatternDetails> slot2PatternMap = (Int2ObjectMap<IPatternDetails>) broadenedae$getOptionalField(
                "slot2PatternMap", Int2ObjectMap.class);
        if (slot2PatternMap == null) {
            return;
        }

        boolean[] hasPatternArray = (boolean[]) broadenedae$getFieldValue(this, "hasPatternArray");
        boolean changed = false;
        for (var entry : this.broadenedae$assignedBackingSlots.entrySet()) {
            int backingSlot = entry.getKey();
            if (newAssignedBackingSlots.containsKey(backingSlot)) {
                continue;
            }
            if (broadenedae$isInternalSlotActive(internalInventory[backingSlot])) {
                newAssignedBackingSlots.putIfAbsent(backingSlot, entry.getValue());
                continue;
            }

            var slotStack = patternInventory.getStackInSlot(backingSlot);
            if (!slotStack.isEmpty() && !UniversalPatternSupport.isWildcardPattern(slotStack)) {
                continue;
            }

            changed |= broadenedae$clearBackingSlot(backingSlot, internalInventory[backingSlot], slot2PatternMap,
                    hasPatternArray);
        }

        if (changed) {
            broadenedae$invokeNoArgs(this, "reCalculatePatternSlotMap");
            broadenedae$setFieldValue(this, "needPatternSync", true);
        }
    }

    @Unique
    private boolean broadenedae$clearBackingSlot(int slotIndex, Object internalSlot,
            Int2ObjectMap<IPatternDetails> slot2PatternMap, boolean[] hasPatternArray) {
        boolean hadPattern = slot2PatternMap.remove(slotIndex) != null || hasPatternArray[slotIndex];
        hasPatternArray[slotIndex] = false;
        broadenedae$copyItemCatalysts(slotIndex, -1);
        broadenedae$copyFluidCatalysts(slotIndex, -1);
        broadenedae$invokeOneArg(this, "reCalculateCatalystItemMap", int.class, slotIndex);
        broadenedae$invokeOneArg(this, "reCalculateCatalystFluidMap", int.class, slotIndex);
        if (!hadPattern) {
            return false;
        }

        Object cacheManager = broadenedae$getFieldValue(internalSlot, "cacheManager");
        broadenedae$invokeNoArgs(cacheManager, "clearAllCaches");
       broadenedae$invokeOneArg(this, "removeSlotFromGTRecipeCache", int.class, slotIndex);
        broadenedae$refundSlot(internalSlot);
        broadenedae$refundPatternBufferToGrid();
        return true;
    }

    // GTLCore 1.2.3.0 changed refundSlot(InternalSlot) to refundSlot(itemMap, fluidMap); fetch the
    // two inventories from the slot reflectively and call the new two-argument signature.
    @Unique
    private void broadenedae$refundSlot(Object internalSlot) {
        if (internalSlot == null) {
            return;
        }
        try {
            Object itemInventory = broadenedae$invokeNoArgsReturn(internalSlot, "getItemInventory");
            Object fluidInventory = broadenedae$invokeNoArgsReturn(internalSlot, "getFluidInventory");
            Method method = broadenedae$findMethod(this.getClass(), "refundSlot",
                    itemInventory.getClass(), fluidInventory.getClass());
            method.invoke(this, itemInventory, fluidInventory);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to refund GTL pattern buffer slot", exception);
        }
    }

    @Unique
    private boolean broadenedae$isInternalSlotActive(Object internalSlot) {
        try {
            Method method = broadenedae$findMethod(internalSlot.getClass(), "isActive");
            return (Boolean) method.invoke(internalSlot);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to query GTL internal slot activity", exception);
        }
    }

    @Unique
    private int broadenedae$resolveSlot(IPatternDetails details) {
        Integer slotIndex = broadenedae$getMappedSlot(details);
        if (slotIndex != null) {
            return slotIndex;
        }
        try {
            Method slotIndexMethod = details.getClass().getMethod("slotIndex");
            Object rawSlotIndex = slotIndexMethod.invoke(details);
            if (rawSlotIndex instanceof Integer integer) {
                return integer;
            }
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException ignored) {
            BroadenedAeMod.LOGGER.debug("broadenedae: failed to resolve GTL pattern slot via reflective slotIndex()", ignored);
        }
        return -1;
    }

    @Unique
    private IPatternDetails broadenedae$restoreSlotScaling(IPatternDetails fullPattern, List<IPatternDetails> existingPatterns) {
        if (existingPatterns == null || existingPatterns.isEmpty()) {
            broadenedae$applyProviderScalingLimit(fullPattern);
            return fullPattern;
        }

        for (var existingPattern : existingPatterns) {
            var restored = PatternDetailsExpander.restoreRequestedScaling(existingPattern, fullPattern);
            PatternDetailsExpander.copyScalingState(existingPattern, restored);
            broadenedae$applyProviderScalingLimit(restored);
            if (PatternDetailsExpander.captureWrapperMetadata(existingPattern) != null || existingPattern != restored) {
                return restored;
            }
        }

        var representative = existingPatterns.get(0);
        PatternDetailsExpander.copyScalingState(representative, fullPattern);
        broadenedae$applyProviderScalingLimit(fullPattern);
        return fullPattern;
    }

    @Unique
    private void broadenedae$applyProviderScalingLimit(IPatternDetails details) {
        var processingPattern = PatternDetailsExpander.unwrapToBaseProcessing(details);
        if (processingPattern == null || !UniversalPatternScalingSupport.allowsScaling(details)
                || UniversalPatternScalingSupport.getScalingLimit(details) > 0) {
            return;
        }
        if (!UniversalPatternScalingSupport.providerAllowsScaling(this)) {
            return;
        }

        int providerLimit = UniversalPatternScalingSupport.getProviderScalingLimit(this);
        int computedLimit = UniversalPatternScalingSupport.computeProviderMultiplier(processingPattern, providerLimit);
        UniversalPatternScalingSupport.setScalingState(details, true, computedLimit);
    }

    @Unique
    private IPatternDetails broadenedae$buildStableExposedDetails(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            InternalInventory terminalInventory, IPatternDetails details) {
        int slot = -1;
        IPatternDetails sourceDetails = details;
        if (details instanceof StableResolvedPatternDetails wrappedDetails) {
            slot = wrappedDetails.slotIndex();
            sourceDetails = wrappedDetails.delegate();
        } else if (details instanceof SlottedPatternDetails slottedDetails) {
            slot = slottedDetails.slotIndex();
        } else {
            Integer mappedSlot = broadenedae$getMappedSlot(details);
            if (mappedSlot != null) {
                slot = mappedSlot;
            }
        }

        if (slot < 0 || slot >= terminalInventory.size()) {
            return details;
        }

        var patternStack = terminalInventory.getStackInSlot(slot);
        var targetRecipeId = patternStack == null || patternStack.isEmpty() ? null
                : StablePatternMetadata.readTargetRecipeId(patternStack);
        if (targetRecipeId == null) {
            return details;
        }

        var resolvedRecipe = StablePatternRecipeResolver.resolveRecipe(machine, patternStack, sourceDetails, false);
        if (resolvedRecipe == null) {
            return null;
        }

        return new StableResolvedPatternDetails(sourceDetails, slot,
                StableRecipeEncodingHelper.buildOutputArray(resolvedRecipe));
    }

    @Unique
    private void broadenedae$bindSlotRecipe(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine, int slot,
            com.gregtechceu.gtceu.api.recipe.GTRecipe resolvedRecipe, String phase) {
        if (!broadenedae$isUsableSlot(machine, slot)) {
            return;
        }

        Object internalSlot = broadenedae$getInternalSlotAt(machine, slot);
        if (internalSlot == null) {
            return;
        }

        var circuit = StablePatternRecipeResolver.getRequiredCircuit(resolvedRecipe);
        Object cacheManager = broadenedae$invokeNoArgsReturn(internalSlot, "getCacheManager");
        broadenedae$invokeNoArgs(cacheManager, "clearAllCaches");
        if (circuit >= 0) {
            broadenedae$invokeOneArg(broadenedae$invokeNoArgsReturn(internalSlot, "getCacheManager"),
                    "setCircuitCache", int.class, circuit);
        }

        this.removeSlotFromGTRecipeCache(slot);
        broadenedae$setSlotCacheRecipe(slot, resolvedRecipe);
        if (circuit >= 0) {
            BroadenedAeMod.LOGGER.debug(
                    "Bound stable pattern in slot {} to GT recipe {} during {} and restored hidden circuit {}.",
                    slot, resolvedRecipe.id, phase, circuit);
        } else {
            BroadenedAeMod.LOGGER.debug("Bound stable pattern in slot {} to GT recipe {} during {}.", slot,
                   resolvedRecipe.id, phase);
       }
    }

    // Fetches the internal inventory as Object[] so the inaccessible InternalSlot[] element type never
    // has to be referenced at compile time; compatible with both the old and the 1.2.3.0 layouts.
    @Unique
    private Object[] broadenedae$getInternalInventory(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine) {
        try {
            Method method = broadenedae$findMethod(machine.getClass(), "getInternalInventory");
            return (Object[]) method.invoke(machine);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to read internal inventory reflectively.", exception);
            return null;
        }
    }

    @Unique
    private Object broadenedae$getInternalSlotAt(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine, int slot) {
        Object[] internalInventory = broadenedae$getInternalInventory(machine);
        if (internalInventory == null || slot < 0 || slot >= internalInventory.length) {
            return null;
        }
        return internalInventory[slot];
    }

    // GTLCore 1.2.3.0 moved getMETrait() to MEPatternBufferPartMachineBase; @Shadow cannot resolve
    // inherited methods, so call it reflectively to stay compatible with both old and new layouts.
    @Unique
    private void broadenedae$setSlotCacheRecipe(int slot,
            com.gregtechceu.gtceu.api.recipe.GTRecipe resolvedRecipe) {
        try {
            Object trait = broadenedae$invokeNoArgs("getMETrait", Object.class);
            if (trait == null) {
                return;
            }
            Method method = broadenedae$findMethod(trait.getClass(), "setSlotCacheRecipe", int.class,
                    com.gregtechceu.gtceu.api.recipe.GTRecipe.class);
            method.invoke(trait, slot, resolvedRecipe);
        } catch (RuntimeException | ReflectiveOperationException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to set slot cache recipe for slot {} via reflection.", slot, exception);
        }
    }

    @Unique
    private Integer broadenedae$getMappedSlot(IPatternDetails details) {
        if (this.patternSlotMap == null || details == null) {
            return null;
        }
        if (this.patternSlotMap.containsKey(details)) {
            return this.patternSlotMap.get(details);
        }

        var canonicalDetails = broadenedae$canonicalPatternForLookup(details);
        for (var entry : this.patternSlotMap.entrySet()) {
            if (broadenedae$matchesPatternKey(entry.getKey(), canonicalDetails)) {
                return entry.getValue();
            }
        }
        return null;
    }

    @Unique
    private boolean broadenedae$isUsableSlot(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine, int slot) {
        if (machine == null || slot < 0) {
            return false;
        }

        var terminalInventory = machine.getTerminalPatternInventory();
        // GTLCore 1.2.3.0 returns MEPatternBufferPartMachineBase$InternalSlot[]; referencing that array
        // type directly breaks compilation against the new jar, so fetch it reflectively as Object[].
        Object[] internalInventory = broadenedae$getInternalInventory(machine);
        return terminalInventory != null && internalInventory != null && slot < terminalInventory.size()
                && slot < internalInventory.length;
    }

    @Unique
    private void broadenedae$requestPatternExposureRefresh(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine, int slot,
            String reason) {
        if (!broadenedae$isUsableSlot(machine, slot)) {
            return;
        }

        broadenedae$requestMachinePatternExposureRefresh(machine, reason + " for slot " + slot);
    }

    @Unique
    private void broadenedae$requestMachinePatternExposureRefresh(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine,
            String reason) {
        var level = machine.getLevel();
        if (level instanceof ServerLevel serverLevel) {
            int currentTick = serverLevel.getServer().getTickCount();
            if (this.broadenedae$lastMachinePatternExposureRefreshTick == currentTick) {
                BroadenedAeMod.LOGGER.debug("Skipped duplicate stable pattern provider refresh after {} in tick {}.",
                        reason, currentTick);
                return;
            }
            this.broadenedae$lastMachinePatternExposureRefreshTick = currentTick;
        }

        ICraftingProvider.requestUpdate(machine.getMainNode());
        machine.getMainNode().ifPresent((grid, node) -> {
            grid.getCraftingService().refreshNodeCraftingProvider(node);
            grid.getTickManager().wakeDevice(node);
        });
        BroadenedAeMod.LOGGER.debug("Requested stable pattern provider refresh after {}.", reason);
    }

    @Unique
    private boolean broadenedae$shouldRunDeferredPatternExposureRefresh(String reason, int delayTicks,
            boolean refreshOptimizationBlacklisted) {
        if (delayTicks <= 1 || refreshOptimizationBlacklisted) {
            return true;
        }

        return !("load".equals(reason) || "node recovery".equals(reason))
                || this.broadenedae$pendingNodeRecoveryWildcardRefresh;
    }

    @Unique
    private static boolean broadenedae$sameItemStack(ItemStack left, ItemStack right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        return left.getCount() == right.getCount() && ItemStack.isSameItemSameTags(left, right);
    }

    @Unique
    private static boolean broadenedae$sameFluidStack(FluidStack left, FluidStack right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        return left.getAmount() == right.getAmount()
                && left.getFluid() == right.getFluid()
                && Objects.equals(left.getTag(), right.getTag());
    }

    @Unique
    private boolean broadenedae$isRefreshOptimizationBlacklisted(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine) {
        return GtlPatternBufferRefreshScopeSupport
                .isRefreshOptimizationBlacklisted(broadenedae$getRefreshOptimizationMachineFingerprint(machine));
    }

    @Unique
    private String broadenedae$getRefreshOptimizationMachineFingerprint(
            org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine machine) {
        if (this.broadenedae$refreshOptimizationMachineFingerprint != null) {
            return this.broadenedae$refreshOptimizationMachineFingerprint;
        }

        Object definition = broadenedae$invokeNoArgs("getDefinition", Object.class);
        if (definition == null) {
            Object metaMachine = broadenedae$invokeNoArgs("getMetaMachine", Object.class);
            if (metaMachine != null) {
                try {
                    Method getDefinition = broadenedae$findMethod(metaMachine.getClass(), "getDefinition");
                    definition = getDefinition.invoke(metaMachine);
                } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException ignored) {
                    BroadenedAeMod.LOGGER.debug("broadenedae: failed to read machine definition for refresh-optimization fingerprint", ignored);
                }
            }
        }

        var parts = new ArrayList<String>();
        if (definition != null) {
            broadenedae$appendMachineFingerprintPart(parts, definition, "getName", "name=");
            broadenedae$appendMachineFingerprintPart(parts, definition, "getId", "id=");
            broadenedae$appendMachineFingerprintPart(parts, definition, "getDescriptionId", "desc=");
        }
        if (parts.isEmpty() && machine != null) {
            parts.add(machine.getClass().getName());
        }

        this.broadenedae$refreshOptimizationMachineFingerprint = String.join("|", parts);
        return this.broadenedae$refreshOptimizationMachineFingerprint;
    }

    @Unique
    private void broadenedae$appendMachineFingerprintPart(List<String> parts, Object owner, String methodName,
            String prefix) {
        try {
            Method method = broadenedae$findMethod(owner.getClass(), methodName);
            Object value = method.invoke(owner);
            if (value != null) {
                String text = String.valueOf(value).trim();
                if (!text.isBlank()) {
                    parts.add(prefix + text);
                }
            }
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException ignored) {
            BroadenedAeMod.LOGGER.debug("broadenedae: failed to append machine fingerprint part via {}", methodName, ignored);
        }
    }

    @Unique
    private static IPatternDetails broadenedae$processPatternWithCircuit(Object helper, ItemStack patternStack,
            Level level) {
        try {
            Method method = helper.getClass().getMethod("processPatternWithCircuit", ItemStack.class, Consumer.class,
                    Level.class, boolean.class);
            Object result = method.invoke(helper, patternStack, (Consumer<Integer>) ignored -> {
            }, level, true);
            return (IPatternDetails) result;
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to process GTL pattern with circuit", exception);
        }
    }

    @Unique
    private <T> T broadenedae$invokeNoArgs(String methodName, Class<T> returnType) {
        try {
            Method method = broadenedae$findMethod(this.getClass(), methodName);
            Object result = method.invoke(this);
            return returnType.cast(result);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to invoke GTL method " + methodName, exception);
        }
    }

    @Unique
    private static void broadenedae$invokeNoArgs(Object owner, String methodName) {
        try {
            Method method = broadenedae$findMethod(owner.getClass(), methodName);
            method.invoke(owner);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to invoke method " + methodName, exception);
        }
    }

    @Unique
    private static Object broadenedae$invokeNoArgsReturn(Object owner, String methodName) {
        try {
            Method method = broadenedae$findMethod(owner.getClass(), methodName);
            return method.invoke(owner);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to invoke method " + methodName, exception);
        }
    }

    @Unique
    private static void broadenedae$invokeOneArg(Object owner, String methodName, Class<?> parameterType, Object arg) {
        try {
            Method method = broadenedae$findMethod(owner.getClass(), methodName, parameterType);
            method.invoke(owner, arg);
        } catch (IllegalAccessException | InvocationTargetException | NoSuchMethodException exception) {
            throw new RuntimeException("Failed to invoke method " + methodName, exception);
        }
    }

    @Unique
    private Object broadenedae$getFieldValue(Object owner, String fieldName) {
        Class<?> current = owner.getClass();
        while (current != null) {
            try {
                var field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(owner);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (IllegalAccessException exception) {
                throw new RuntimeException("Failed to read field " + fieldName, exception);
            }
        }
        throw new RuntimeException("Missing field: " + fieldName);
    }

    @Unique
    private Object broadenedae$getOptionalField(String fieldName, Class<?> expectedType) {
        Class<?> current = this.getClass();
        while (current != null) {
            try {
                var field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                Object value = field.get(this);
                return expectedType.isInstance(value) ? value : null;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (IllegalAccessException exception) {
                throw new RuntimeException("Failed to read field " + fieldName, exception);
            }
        }
        return null;
    }

    @Unique
    private boolean broadenedae$getBooleanField(String fieldName) {
        Object value = broadenedae$getFieldValue(this, fieldName);
        return value instanceof Boolean bool && bool;
    }

    @Unique
    private void broadenedae$setFieldValue(Object owner, String fieldName, Object value) {
        Class<?> current = owner.getClass();
        while (current != null) {
            try {
                var field = current.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.set(owner, value);
                return;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (IllegalAccessException exception) {
                throw new RuntimeException("Failed to write field " + fieldName, exception);
            }
        }
        throw new RuntimeException("Missing field: " + fieldName);
    }

    @Unique
    private static Method broadenedae$findMethod(Class<?> type, String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Class<?> current = type;
        while (current != null) {
            try {
                Method method = current.getDeclaredMethod(methodName, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }

        Method method = type.getMethod(methodName, parameterTypes);
        method.setAccessible(true);
        return method;
    }

    @Unique
    private record broadenedae$AssignedWildcardSlot(int sourceSlot, String fingerprint) {
    }
}
