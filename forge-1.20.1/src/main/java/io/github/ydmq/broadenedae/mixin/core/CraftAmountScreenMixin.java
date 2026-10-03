package io.github.ydmq.broadenedae.mixin.core;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.NumberEntryWidget;
import appeng.client.gui.me.crafting.CraftAmountScreen;
import appeng.menu.me.crafting.CraftAmountMenu;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.crafting.LongCraftAmountMenuBridge;
import io.github.ydmq.broadenedae.core.crafting.LongCraftNumberEntryBridge;
import io.github.ydmq.broadenedae.core.crafting.LongCraftOrderSupport;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

@Mixin(value = CraftAmountScreen.class, remap = false)
abstract class CraftAmountScreenMixin extends AEBaseScreen<CraftAmountMenu> {
    @Shadow
    @Final
    private Button next;

    @Shadow
    @Final
    private NumberEntryWidget amountToCraft;

    @Unique
    private boolean broadenedae$requestedAmountInitialized;

    @Unique
    private boolean broadenedae$longWidgetMode;

    protected CraftAmountScreenMixin(CraftAmountMenu menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void broadenedae$initLongAmountWidget(CraftAmountMenu menu, Inventory inventory, Component title,
            ScreenStyle style, CallbackInfo ci) {
        if (FeatureToggles.isGtlCoreLongCraftProvided()) {
            // GTLCore owns the long-amount widget; never clamp its max value / text length back down.
            return;
        }
        if (FeatureToggles.isUnlimitedCraftOrdersEnabled()) {
            this.broadenedae$applyLongWidgetMode();
        } else {
            this.broadenedae$applyDefaultWidgetMode();
        }
    }

    @Inject(method = "updateBeforeRender", at = @At("TAIL"))
    private void broadenedae$syncLongAmountWidget(CallbackInfo ci) {
        if (FeatureToggles.isGtlCoreLongCraftProvided()) {
            // GTLCore drives the next-button state for long amounts; touching next.active here would fight it.
            return;
        }

        if (!(this.getMenu() instanceof LongCraftAmountMenuBridge bridge)) {
            return;
        }

        if (bridge.broadenedae$isLongCraftOrderEnabled()) {
            if (!this.broadenedae$longWidgetMode) {
                this.broadenedae$applyLongWidgetMode();
            }
            if (!this.broadenedae$requestedAmountInitialized) {
                this.amountToCraft.setLongValue(bridge.broadenedae$getRequestedAmount());
                this.broadenedae$requestedAmountInitialized = true;
            }
            this.next.active = this.amountToCraft.getLongValue().orElse(0L) > 0L;
        } else {
            if (this.broadenedae$longWidgetMode) {
                this.broadenedae$applyDefaultWidgetMode();
            }
            this.next.active = this.amountToCraft.getIntValue().orElse(0) > 0;
        }
    }

    @Inject(method = "confirm", at = @At("HEAD"), cancellable = true)
    private void broadenedae$confirmLongCraftAmount(CallbackInfo ci) {
        if (!(this.getMenu() instanceof LongCraftAmountMenuBridge bridge)
                || !bridge.broadenedae$isLongCraftOrderEnabled()) {
            return;
        }

        long amount = this.amountToCraft.getLongValue().orElse(0L);
        if (amount <= 0L) {
            ci.cancel();
            return;
        }

        bridge.broadenedae$confirmLong(amount, this.amountToCraft.startsWithEquals(), hasShiftDown());
        ci.cancel();
    }

    @Unique
    private void broadenedae$applyLongWidgetMode() {
        this.amountToCraft.setMaxValue(LongCraftOrderSupport.MAX_CRAFT_AMOUNT);
        if (this.amountToCraft instanceof LongCraftNumberEntryBridge bridge) {
            bridge.broadenedae$setTextFieldMaxLength(LongCraftOrderSupport.LONG_CRAFT_TEXT_MAX_LENGTH);
        }
        this.broadenedae$longWidgetMode = true;
    }

    @Unique
    private void broadenedae$applyDefaultWidgetMode() {
        this.amountToCraft.setMaxValue(LongCraftOrderSupport.DEFAULT_MAX_CRAFT_AMOUNT);
        if (this.amountToCraft instanceof LongCraftNumberEntryBridge bridge) {
            bridge.broadenedae$setTextFieldMaxLength(LongCraftOrderSupport.DEFAULT_CRAFT_TEXT_MAX_LENGTH);
        }
        this.broadenedae$longWidgetMode = false;
    }
}
