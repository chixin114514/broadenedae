package io.github.ydmq.broadenedae.mixin.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.helpers.IPatternTerminalMenuHost;
import appeng.menu.MenuOpener;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.FakeSlot;
import appeng.parts.encoding.EncodingMode;
import appeng.util.ConfigInventory;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.compat.eaep.PendingTerminalReopenContext;
import io.github.ydmq.broadenedae.compat.eaep.StablePatternMenuHost;
import io.github.ydmq.broadenedae.compat.gtceu.StablePatternContext;
import io.github.ydmq.broadenedae.compat.gtceu.StablePatternMetadata;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternPrimaryOutputs;
import io.github.ydmq.broadenedae.core.primaryoutput.PrimaryOutputMode;
import io.github.ydmq.broadenedae.core.primaryoutput.ProcessingPrimaryOutputMenu;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

@Mixin(value = PatternEncodingTermMenu.class, remap = false)
public abstract class PatternEncodingTermMenuMixin implements ProcessingPrimaryOutputMenu, StablePatternMenuHost {
    @Shadow
    public abstract EncodingMode getMode();

    @Shadow
    public abstract FakeSlot[] getProcessingOutputSlots();

    @Shadow
    private ConfigInventory encodedInputsInv;

    @Shadow
    private ConfigInventory encodedOutputsInv;

    @Unique
    private static final String BROADENEDAE_ACTION_TOGGLE_OUTPUT = "broadenedaeToggleOutput";

    @Unique
    private static final String BROADENEDAE_ACTION_SET_CONTEXT = "broadenedae.set_context";

    @Unique
    private static final String BROADENEDAE_ACTION_CLEAR_CONTEXT = "broadenedae.clear_context";

    @Unique
    private boolean[] broadenedae$extraSelectedOutputs = new boolean[0];

    @Unique
    private String broadenedae$outputSignature = "";

    @Unique
    private StablePatternContext broadenedae$pendingStableContext;

    @Inject(method = "<init>(Lnet/minecraft/world/inventory/MenuType;ILnet/minecraft/world/entity/player/Inventory;Lappeng/helpers/IPatternTerminalMenuHost;Z)V", at = @At("TAIL"))
    private void broadenedae$initSelections(MenuType<?> menuType, int id,
            net.minecraft.world.entity.player.Inventory playerInventory, IPatternTerminalMenuHost host,
            boolean bindInventory, CallbackInfo ci) {
        this.broadenedae$ensureToggleClientActionRegistered();
        this.broadenedae$ensureStableContextClientActionsRegistered();
        this.broadenedae$refreshOutputSelections();

        if (!((AEBaseMenuAccessor) this).broadenedae$invokeIsClientSide()
                && playerInventory != null
                && playerInventory.player instanceof ServerPlayer serverPlayer) {
            var currentLocator = ((PatternEncodingTermMenu) (Object) this).getLocator();
            var restoredContext = PendingTerminalReopenContext.consumePendingContextForReopenedMenu(serverPlayer, id,
                    currentLocator);
            if (restoredContext != null) {
                this.broadenedae$setPendingStableContext(restoredContext);
            }
        }
    }

    @Inject(method = "onSlotChange", at = @At("TAIL"))
    private void broadenedae$syncSelectionsOnSlotChange(Slot slot, CallbackInfo ci) {
        this.broadenedae$refreshOutputSelections();
    }

    @Inject(method = "onServerDataSync", at = @At("TAIL"))
    private void broadenedae$syncSelectionsOnDataSync(CallbackInfo ci) {
        this.broadenedae$refreshOutputSelections();
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void broadenedae$clearStableContextOnClear(CallbackInfo ci) {
        if (!FeatureToggles.isAe2StableChanceEnabled()) {
            this.broadenedae$clearPendingStableContext();
            return;
        }
        if (((AEBaseMenuAccessor) this).broadenedae$invokeIsClientSide()) {
            this.broadenedae$clearAndSyncPendingStableContext();
        } else {
            this.broadenedae$clearPendingStableContext();
        }
    }

    @Inject(method = "setMode", at = @At("HEAD"))
    private void broadenedae$clearStableContextOnModeSwitch(EncodingMode mode, CallbackInfo ci) {
        if (!FeatureToggles.isAe2StableChanceEnabled()) {
            this.broadenedae$clearPendingStableContext();
            return;
        }
        if (mode == EncodingMode.PROCESSING) {
            return;
        }

        if (((AEBaseMenuAccessor) this).broadenedae$invokeIsClientSide()) {
            this.broadenedae$clearAndSyncPendingStableContext();
        } else {
            this.broadenedae$clearPendingStableContext();
        }
    }

    @Inject(method = "encodeProcessingPattern", at = @At("RETURN"), cancellable = true)
    private void broadenedae$storePrimaryOutputs(CallbackInfoReturnable<ItemStack> cir) {
        ItemStack encodedPattern = cir.getReturnValue();
        if (encodedPattern == null || encodedPattern.isEmpty()) {
            return;
        }

        int populatedOutputCount = this.broadenedae$getPopulatedOutputCount();
        PatternPrimaryOutputs.updateEncodedPatternMetadata(encodedPattern, populatedOutputCount);

        if (FeatureToggles.isSelectablePrimaryOutputEnabled() && this.getMode() == EncodingMode.PROCESSING) {
            PatternPrimaryOutputs.writeSelectedOutputs(encodedPattern, this.broadenedae$getSelectedCompactOutputIndices());
        } else if (FeatureToggles.isAe2AllPrimaryEnabled()
                && BroadenedAeConfig.mode() != PrimaryOutputMode.SELECTABLE_OUTPUTS_PRIMARY) {
            PatternPrimaryOutputs.writeSelectedOutputs(encodedPattern, null);
        }

        var pendingContext = this.broadenedae$pendingStableContext;
        if (FeatureToggles.isAe2StableChanceEnabled()
                && pendingContext != null
                && this.broadenedae$matchesPendingContext(pendingContext, encodedPattern)) {
            StablePatternMetadata.writePatternMetadata(encodedPattern, pendingContext);
        }

        cir.setReturnValue(encodedPattern);
    }

    @Override
    public boolean broadenedae$isSelectableMode() {
        return FeatureToggles.isSelectablePrimaryOutputEnabled() && this.getMode() == EncodingMode.PROCESSING;
    }

    @Override
    public boolean broadenedae$isProcessingOutputPrimary(int slotIndex) {
        if (!this.broadenedae$isSelectableMode()) {
            return false;
        }

        var outputs = this.getProcessingOutputSlots();
        this.broadenedae$ensureSelectionCapacity(outputs.length);
        if (slotIndex < 0 || slotIndex >= outputs.length || outputs[slotIndex].getItem().isEmpty()) {
            return false;
        }

        return slotIndex == this.broadenedae$getFixedPrimarySlotIndex() || this.broadenedae$extraSelectedOutputs[slotIndex];
    }

    @Override
    public void broadenedae$toggleProcessingOutputPrimary(int slotIndex) {
        if (!this.broadenedae$isSelectableMode()) {
            return;
        }

        if (((AEBaseMenuAccessor) this).broadenedae$invokeIsClientSide()) {
            this.broadenedae$ensureToggleClientActionRegistered();
            ((AEBaseMenuAccessor) this).broadenedae$invokeSendClientAction(BROADENEDAE_ACTION_TOGGLE_OUTPUT,
                    Integer.valueOf(slotIndex));
        }
        this.broadenedae$toggleProcessingOutputPrimaryInternal(Integer.valueOf(slotIndex));
    }

    @Unique
    private void broadenedae$ensureToggleClientActionRegistered() {
        var accessor = (AEBaseMenuAccessor) this;
        if (!accessor.broadenedae$getClientActions().containsKey(BROADENEDAE_ACTION_TOGGLE_OUTPUT)) {
            accessor.broadenedae$invokeRegisterClientAction(BROADENEDAE_ACTION_TOGGLE_OUTPUT,
                    Integer.class,
                    this::broadenedae$toggleProcessingOutputPrimaryInternal);
        }
    }

    @Unique
    private void broadenedae$ensureStableContextClientActionsRegistered() {
        var accessor = (AEBaseMenuAccessor) this;
        if (!accessor.broadenedae$getClientActions().containsKey(BROADENEDAE_ACTION_SET_CONTEXT)) {
            accessor.broadenedae$invokeRegisterClientAction(BROADENEDAE_ACTION_SET_CONTEXT,
                    String.class,
                    this::broadenedae$applySerializedContext);
        }
        if (!accessor.broadenedae$getClientActions().containsKey(BROADENEDAE_ACTION_CLEAR_CONTEXT)) {
            accessor.broadenedae$invokeRegisterClientAction(BROADENEDAE_ACTION_CLEAR_CONTEXT,
                    this::broadenedae$clearPendingStableContext);
        }
    }

    @Unique
    private void broadenedae$toggleProcessingOutputPrimaryInternal(Integer slotIndexValue) {
        int slotIndex = slotIndexValue == null ? -1 : slotIndexValue.intValue();
        int fixedSlot = this.broadenedae$getFixedPrimarySlotIndex();
        var outputs = this.getProcessingOutputSlots();
        this.broadenedae$ensureSelectionCapacity(outputs.length);
        if (slotIndex <= -1 || slotIndex >= outputs.length || slotIndex == fixedSlot || outputs[slotIndex].getItem().isEmpty()) {
            return;
        }

        this.broadenedae$extraSelectedOutputs[slotIndex] = !this.broadenedae$extraSelectedOutputs[slotIndex];
    }

    @Unique
    private void broadenedae$refreshOutputSelections() {
        var outputs = this.getProcessingOutputSlots();
        this.broadenedae$ensureSelectionCapacity(outputs.length);

        String newSignature = this.broadenedae$computeOutputSignature();
        if (!Objects.equals(newSignature, this.broadenedae$outputSignature)) {
            this.broadenedae$restoreOutputSelections();
            this.broadenedae$outputSignature = newSignature;
        }

        int fixedSlot = this.broadenedae$getFixedPrimarySlotIndex();
        for (int i = 0; i < outputs.length; i++) {
            if (i == fixedSlot) {
                continue;
            }
            if (outputs[i].getItem().isEmpty()) {
                this.broadenedae$extraSelectedOutputs[i] = false;
            }
        }
    }

    @Unique
    private void broadenedae$restoreOutputSelections() {
        Arrays.fill(this.broadenedae$extraSelectedOutputs, false);
        if (!this.broadenedae$isSelectableMode()) {
            return;
        }

        var encodedPattern = ((PatternEncodingTermMenuAccessor) this).broadenedae$getEncodedPatternSlot().getItem();
        if (encodedPattern.isEmpty()) {
            return;
        }

        this.broadenedae$applySelectedCompactOutputIndices(
                PatternPrimaryOutputs.getPrimaryOutputIndices(encodedPattern, this.broadenedae$getPopulatedOutputCount()));
    }

    @Unique
    private void broadenedae$applySelectedCompactOutputIndices(int[] selectedCompactIndices) {
        if (selectedCompactIndices == null || selectedCompactIndices.length == 0) {
            return;
        }

        var outputs = this.getProcessingOutputSlots();
        int compactIndex = 0;
        for (int slotIndex = 0; slotIndex < outputs.length; slotIndex++) {
            if (outputs[slotIndex].getItem().isEmpty()) {
                continue;
            }
            if (compactIndex > 0 && broadenedae$contains(selectedCompactIndices, compactIndex)) {
                this.broadenedae$extraSelectedOutputs[slotIndex] = true;
            }
            compactIndex++;
        }
    }

    @Unique
    private int broadenedae$getPopulatedOutputCount() {
        int count = 0;
        for (var output : this.getProcessingOutputSlots()) {
            if (!output.getItem().isEmpty()) {
                count++;
            }
        }
        return count;
    }

    @Unique
    private static boolean broadenedae$contains(int[] values, int target) {
        for (int value : values) {
            if (value == target) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private void broadenedae$ensureSelectionCapacity(int outputCount) {
        if (outputCount < 0) {
            outputCount = 0;
        }
        if (this.broadenedae$extraSelectedOutputs.length == outputCount) {
            return;
        }

        this.broadenedae$extraSelectedOutputs = Arrays.copyOf(this.broadenedae$extraSelectedOutputs, outputCount);
    }

    @Unique
    private int broadenedae$getFixedPrimarySlotIndex() {
        var outputs = this.getProcessingOutputSlots();
        for (int i = 0; i < outputs.length; i++) {
            if (!outputs[i].getItem().isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    @Unique
    private int[] broadenedae$getSelectedCompactOutputIndices() {
        var outputs = this.getProcessingOutputSlots();
        this.broadenedae$ensureSelectionCapacity(outputs.length);
        var selected = new ArrayList<Integer>();
        boolean primaryAssigned = false;
        int compactIndex = 0;

        for (int slotIndex = 0; slotIndex < outputs.length; slotIndex++) {
            if (outputs[slotIndex].getItem().isEmpty()) {
                continue;
            }

            if (!primaryAssigned) {
                selected.add(Integer.valueOf(compactIndex));
                primaryAssigned = true;
            } else if (this.broadenedae$extraSelectedOutputs[slotIndex]) {
                selected.add(Integer.valueOf(compactIndex));
            }
            compactIndex++;
        }

        int[] indices = new int[selected.size()];
        for (int i = 0; i < selected.size(); i++) {
            indices[i] = selected.get(i).intValue();
        }
        return indices;
    }

    @Override
    public StablePatternContext broadenedae$getPendingStableContext() {
        return this.broadenedae$pendingStableContext;
    }

    @Override
    public void broadenedae$setPendingStableContext(StablePatternContext context) {
        this.broadenedae$pendingStableContext = context;
    }

    @Override
    public void broadenedae$clearPendingStableContext() {
        this.broadenedae$pendingStableContext = null;
    }

    @Override
    public void broadenedae$setAndSyncPendingStableContext(StablePatternContext context) {
        this.broadenedae$pendingStableContext = context;
        if (((AEBaseMenuAccessor) this).broadenedae$invokeIsClientSide() && context != null) {
            ((AEBaseMenuAccessor) this).broadenedae$invokeSendClientAction(BROADENEDAE_ACTION_SET_CONTEXT,
                    context.serialize());
        }
    }

    @Override
    public void broadenedae$clearAndSyncPendingStableContext() {
        this.broadenedae$pendingStableContext = null;
        if (((AEBaseMenuAccessor) this).broadenedae$invokeIsClientSide()) {
            ((AEBaseMenuAccessor) this).broadenedae$invokeSendClientAction(BROADENEDAE_ACTION_CLEAR_CONTEXT);
        }
    }

    @Override
    public ItemStack broadenedae$getEncodedPatternStack() {
        return ((PatternEncodingTermMenuAccessor) this).broadenedae$getEncodedPatternSlot().getItem();
    }

    @Override
    public void broadenedae$setEncodedPatternStack(ItemStack stack) {
        var slot = ((PatternEncodingTermMenuAccessor) this).broadenedae$getEncodedPatternSlot();
        slot.set(stack == null ? ItemStack.EMPTY : stack);
        slot.setChanged();
    }

    @Override
    public boolean broadenedae$applyPendingStableMetadataToEncodedPattern(String reason) {
        var pendingContext = this.broadenedae$pendingStableContext;
        var encodedPattern = this.broadenedae$getEncodedPatternStack();
        if (pendingContext == null || encodedPattern.isEmpty() || !PatternDetailsHelper.isEncodedPattern(encodedPattern)) {
            return false;
        }
        if (!this.broadenedae$matchesPendingContext(pendingContext, encodedPattern)) {
            return false;
        }

        StablePatternMetadata.writePatternMetadata(encodedPattern, pendingContext);
        this.broadenedae$setEncodedPatternStack(encodedPattern);
        return true;
    }

    @Unique
    private void broadenedae$applySerializedContext(String rawContext) {
        this.broadenedae$pendingStableContext = StablePatternContext.deserialize(rawContext);
    }

    @Unique
    private boolean broadenedae$matchesPendingContext(StablePatternContext pendingContext, ItemStack encodedPattern) {
        String currentInputFingerprint = StablePatternMetadata.fingerprint(this.encodedInputsInv, true);
        String currentOutputFingerprint = StablePatternMetadata.fingerprint(this.encodedOutputsInv, false);
        if (Objects.equals(pendingContext.inputFingerprint(), currentInputFingerprint)
                && Objects.equals(pendingContext.outputFingerprint(), currentOutputFingerprint)) {
            return true;
        }

        try {
            var details = PatternDetailsHelper.decodePattern(encodedPattern, null);
            if (details != null) {
                String decodedInputFingerprint = StablePatternMetadata
                        .fingerprint(StablePatternMetadata.describePatternInputs(details));
                String decodedOutputFingerprint = StablePatternMetadata
                        .fingerprint(StablePatternMetadata.describePatternOutputs(details));
                return Objects.equals(pendingContext.inputFingerprint(), decodedInputFingerprint)
                        && Objects.equals(pendingContext.outputFingerprint(), decodedOutputFingerprint);
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    @Unique
    private String broadenedae$computeOutputSignature() {
        StringBuilder signature = new StringBuilder();
        var outputs = this.getProcessingOutputSlots();
        for (int i = 0; i < outputs.length; i++) {
            ItemStack stack = outputs[i].getItem();
            if (stack.isEmpty()) {
                continue;
            }

            signature.append(i)
                    .append('=')
                    .append(stack.getItem().builtInRegistryHolder().key().location());
            CompoundTag stackTag = ItemStackData.readOrNull(stack);
            if (stackTag != null) {
                signature.append(stackTag);
            }
            signature.append(';');
        }

        signature.append('|');
        ItemStack encodedPattern = ((PatternEncodingTermMenuAccessor) this).broadenedae$getEncodedPatternSlot().getItem();
        if (!encodedPattern.isEmpty()) {
            signature.append(encodedPattern.getItem().builtInRegistryHolder().key().location());
            CompoundTag patternTag = ItemStackData.readOrNull(encodedPattern);
            if (patternTag != null) {
                signature.append(patternTag);
            }
        }
        return signature.toString();
    }
}
