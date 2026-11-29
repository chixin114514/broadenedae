package io.github.ydmq.broadenedae.mixin.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.config.LockCraftingMode;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderTarget;
import appeng.util.inv.AppEngInternalInventory;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternDetailsExpander;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternPrimaryOutputs;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(value = PatternProviderLogic.class, remap = false)
public abstract class PatternProviderLogicMixin {
    @Unique
    private boolean broadenedae$reloadSensitiveRefreshPending;

    @Shadow
    @Final
    private List<IPatternDetails> patterns;

    @Shadow
    @Final
    private AppEngInternalInventory patternInventory;

    @Shadow
    @Final
    private Set<AEKey> patternInputs;

    @Shadow
    @Final
    private PatternProviderLogicHost host;

    @Shadow
    @Final
    private IManagedGridNode mainNode;

    @Shadow
    @Final
    private List<GenericStack> sendList;

    @Shadow
    private Direction sendDirection;

    @Shadow
    private int roundRobinIndex;

    @Invoker(value = "getActiveSides", remap = false)
    protected abstract Set<Direction> broadenedae$getActiveSides();

    @Invoker(value = "getCraftingLockedReason", remap = false)
    protected abstract LockCraftingMode broadenedae$getCraftingLockedReason();

    @Invoker(value = "findAdapter", remap = false)
    protected abstract PatternProviderTarget broadenedae$findAdapter(Direction direction);

    @Invoker(value = "isBlocking", remap = false)
    protected abstract boolean broadenedae$isBlocking();

    @Invoker(value = "adapterAcceptsAll", remap = false)
    protected abstract boolean broadenedae$adapterAcceptsAll(PatternProviderTarget target, KeyCounter[] inputHolder);

    @Invoker(value = "onPushPatternSuccess", remap = false)
    protected abstract void broadenedae$onPushPatternSuccess(IPatternDetails details);

    @Invoker(value = "sendStacksOut", remap = false)
    protected abstract boolean broadenedae$sendStacksOut();

    @Invoker(value = "addToSendList", remap = false)
    protected abstract void broadenedae$addToSendList(AEKey what, long amount);

    @Shadow
    public abstract void updatePatterns();

    @Inject(method = "getAvailablePatterns", at = @At("RETURN"), cancellable = true)
    private void broadenedae$expandAvailablePatterns(CallbackInfoReturnable<List<IPatternDetails>> cir) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled()) {
            return;
        }

        var original = cir.getReturnValue();
        var expanded = PatternDetailsExpander.expand(original);
        if (expanded.size() != original.size()) {
            BroadenedAeMod.LOGGER.debug("Expanded AE2 provider patterns from {} to {}.", original.size(), expanded.size());
        }
        cir.setReturnValue(expanded);
    }

    @Inject(method = "pushPattern", at = @At("HEAD"), cancellable = true, remap = false)
    private void broadenedae$pushEquivalentPrimaryPattern(IPatternDetails requestedDetails, KeyCounter[] inputHolder,
            CallbackInfoReturnable<Boolean> cir) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled()
                || !this.sendList.isEmpty()
                || !this.mainNode.isActive()
                || this.patterns.contains(requestedDetails)) {
            return;
        }

        var metadata = PatternDetailsExpander.captureWrapperMetadata(requestedDetails);
        if (metadata == null || metadata.kind() == PatternDetailsExpander.WrapperKind.UNIVERSAL_SLOTTED) {
            return;
        }

        var equivalentPattern = broadenedae$findEquivalentPatternInList(requestedDetails);
        if (equivalentPattern == null) {
            return;
        }

        BroadenedAeMod.LOGGER.debug("WPAE provider push fallback requested={} equivalent={}",
                PatternDetailsExpander.describePattern(requestedDetails),
                PatternDetailsExpander.describePattern(equivalentPattern));
        cir.setReturnValue(broadenedae$pushEquivalentPattern(requestedDetails, inputHolder));
    }

    @Inject(method = "readFromNBT", at = @At("TAIL"))
    private void broadenedae$refreshExposedPatternsAfterReadFromNbt(CompoundTag tag, HolderLookup.Provider registries,
            CallbackInfo ci) {
        if (!broadenedae$hasReloadSensitivePatterns()) {
            return;
        }

        broadenedae$queueReloadSensitivePatternRefresh("nbt read");
    }

    @Inject(method = "onMainNodeStateChanged", at = @At("TAIL"))
    private void broadenedae$refreshExposedPatternsAfterNodeRecovery(CallbackInfo ci) {
        if (!broadenedae$hasReloadSensitivePatterns()) {
            return;
        }

        broadenedae$queueReloadSensitivePatternRefresh("node recovery");
    }

    private IPatternDetails broadenedae$findEquivalentPatternInList(IPatternDetails requestedDetails) {
        var canonicalRequested = PatternDetailsExpander.unwrap(requestedDetails);
        for (var existingPattern : this.patterns) {
            var canonicalExisting = PatternDetailsExpander.unwrap(existingPattern);
            if (canonicalExisting == canonicalRequested || canonicalExisting.equals(canonicalRequested)
                    || canonicalRequested.equals(canonicalExisting)) {
                return existingPattern;
            }
        }
        return null;
    }

    private boolean broadenedae$pushEquivalentPattern(IPatternDetails requestedDetails, KeyCounter[] inputHolder) {
        BlockEntity blockEntity = this.host.getBlockEntity();
        var level = blockEntity.getLevel();
        if (level == null || broadenedae$getCraftingLockedReason() != LockCraftingMode.NONE) {
            return false;
        }

        var pushTargets = new ArrayList<broadenedae$PushTarget>();
        for (var side : broadenedae$getActiveSides()) {
            var targetPos = blockEntity.getBlockPos().relative(side);
            var targetBlockEntity = level.getBlockEntity(targetPos);
            var pushSide = side.getOpposite();
            var machine = ICraftingMachine.of(targetBlockEntity, pushSide);
            if (machine != null && machine.acceptsPlans() && machine.pushPattern(requestedDetails, inputHolder, pushSide)) {
                broadenedae$onPushPatternSuccess(requestedDetails);
                return true;
            }

            var adapter = broadenedae$findAdapter(side);
            if (adapter != null) {
                pushTargets.add(new broadenedae$PushTarget(side, adapter));
            }
        }

        if (!requestedDetails.supportsPushInputsToExternalInventory()) {
            return false;
        }

        broadenedae$rearrangeRoundRobin(pushTargets);
        for (int index = 0; index < pushTargets.size(); index++) {
            var pushTarget = pushTargets.get(index);
            var direction = pushTarget.direction();
            var adapter = pushTarget.target();

            if (broadenedae$isBlocking() && adapter.containsPatternInput(this.patternInputs)) {
                continue;
            }
            if (!broadenedae$adapterAcceptsAll(adapter, inputHolder)) {
                continue;
            }

            requestedDetails.pushInputsToExternalInventory(inputHolder, (what, amount) -> {
                long inserted = adapter.insert(what, amount, appeng.api.config.Actionable.MODULATE);
                if (inserted < amount) {
                    broadenedae$addToSendList(what, amount - inserted);
                }
            });
            broadenedae$onPushPatternSuccess(requestedDetails);
            this.sendDirection = direction;
            broadenedae$sendStacksOut();
            this.roundRobinIndex += index + 1;
            return true;
        }

        return false;
    }

    private <T> void broadenedae$rearrangeRoundRobin(List<T> pushTargets) {
        if (pushTargets.isEmpty()) {
            return;
        }
        this.roundRobinIndex %= pushTargets.size();
        for (int index = 0; index < this.roundRobinIndex; index++) {
            pushTargets.add(pushTargets.get(index));
        }
        pushTargets.subList(0, this.roundRobinIndex).clear();
    }

    private record broadenedae$PushTarget(Direction direction, PatternProviderTarget target) {
    }

    @Unique
    private void broadenedae$queueReloadSensitivePatternRefresh(String reason) {
        if (this.broadenedae$reloadSensitiveRefreshPending) {
            BroadenedAeMod.LOGGER.debug("Skipped duplicate reload-sensitive provider refresh queue for {}.", reason);
            return;
        }

        // readFromNBT runs while the block entity is being loaded from the chunk, i.e. before setLevel(), so
        // nothing can be scheduled yet. Previously the pending flag was still set to true here and never cleared,
        // which made every later "node recovery" refresh get skipped as a duplicate.
        if (!(this.host.getBlockEntity().getLevel() instanceof ServerLevel)) {
            BroadenedAeMod.LOGGER.debug("Deferred reload-sensitive provider refresh for {}: level not ready.", reason);
            return;
        }

        this.broadenedae$reloadSensitiveRefreshPending = true;
        broadenedae$scheduleReloadSensitivePatternRefresh(reason, 1);
        broadenedae$scheduleReloadSensitivePatternRefresh(reason, 20);
        broadenedae$scheduleReloadSensitivePatternRefresh(reason, 60);
    }

    private void broadenedae$scheduleReloadSensitivePatternRefresh(String reason, int delayTicks) {
        var level = this.host.getBlockEntity().getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            this.broadenedae$reloadSensitiveRefreshPending = false;
            return;
        }

        var server = serverLevel.getServer();
        server.tell(new TickTask(server.getTickCount() + Math.max(1, delayTicks), () -> {
            if (!broadenedae$hasReloadSensitivePatterns()) {
                this.broadenedae$reloadSensitiveRefreshPending = false;
                return;
            }
            if (delayTicks > 1 && !this.broadenedae$reloadSensitiveRefreshPending) {
                return;
            }

            if (this.host.getBlockEntity().isRemoved()) {
                this.broadenedae$reloadSensitiveRefreshPending = false;
                return;
            }
            this.updatePatterns();
            this.mainNode.ifPresent((grid, node) -> grid.getTickManager().wakeDevice(node));
            if (this.mainNode.isActive() || delayTicks >= 60) {
                // Release the flag after the last attempt too, so a later node-state change can queue again.
                this.broadenedae$reloadSensitiveRefreshPending = false;
            }
            BroadenedAeMod.LOGGER.debug("WPAE provider {} refresh for {} pattern slots. pending={}", reason,
                    this.patternInventory.size(), this.broadenedae$reloadSensitiveRefreshPending);
        }));
    }

    private boolean broadenedae$hasReloadSensitivePatterns() {
        var level = this.host.getBlockEntity().getLevel();
        for (var stack : this.patternInventory) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            if (UniversalPatternSupport.isWildcardPattern(stack)
                    || PatternPrimaryOutputs.isMultiPrimaryPattern(stack, level)) {
                return true;
            }
        }
        return false;
    }
}
