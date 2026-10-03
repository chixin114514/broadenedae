package io.github.ydmq.broadenedae.mixin.core;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.security.IActionHost;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.ISubMenuHost;
import appeng.menu.MenuOpener;
import appeng.menu.guisync.GuiSync;
import appeng.menu.locator.MenuLocator;
import appeng.menu.me.crafting.CraftAmountMenu;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.menu.slot.AppEngSlot;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.crafting.LongCraftAmountAction;
import io.github.ydmq.broadenedae.core.crafting.LongCraftAmountMenuBridge;
import io.github.ydmq.broadenedae.core.crafting.LongCraftConfirmMenuBridge;
import io.github.ydmq.broadenedae.core.crafting.LongCraftOrderSupport;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

@Mixin(value = CraftAmountMenu.class, remap = false)
abstract class CraftAmountMenuMixin implements LongCraftAmountMenuBridge {
    @Unique
    private static final String BROADENEDAE_ACTION_CONFIRM_LONG = "broadenedae.confirm_long_craft";

    @Shadow
    private AEKey whatToCraft;

    @Shadow
    @Final
    private AppEngSlot craftingItem;

    @Shadow
    @Final
    private ISubMenuHost host;

    // GuiSync ids live in one namespace per menu class hierarchy (AE2's DataSynchronization walks the
    // whole superclass chain and throws "declares the same sync id twice" on a duplicate), so broadenedae
    // claims a high range that AE2 (1-98) and GTLCore (100-102) do not use. Keep these in sync with
    // MenuGuiSyncIdUniquenessTest / GtlCoreGuiSyncIdCollisionCompatTest.
    @GuiSync(200)
    @Unique
    private long broadenedae$requestedAmount = 1L;

    @GuiSync(201)
    @Unique
    private boolean broadenedae$longCraftOrderEnabled = FeatureToggles.shouldManageLongCraftOrders();

    @Inject(method = "<init>", at = @At("TAIL"))
    private void broadenedae$initLongCraftSupport(int id, Inventory playerInventory, ISubMenuHost host, CallbackInfo ci) {
        this.broadenedae$longCraftOrderEnabled = FeatureToggles.shouldManageLongCraftOrders();
        this.broadenedae$ensureLongConfirmActionRegistered();
    }

    @Inject(method = "setWhatToCraft", at = @At("TAIL"))
    private void broadenedae$syncInitialRequestedAmount(AEKey whatToCraft, int initialAmount, CallbackInfo ci) {
        if (FeatureToggles.isGtlCoreLongCraftProvided()) {
            // GTLCore sets the crafting-item display stack itself; do not overwrite it with an int-clamped amount.
            return;
        }
        this.broadenedae$setRequestedAmount(whatToCraft, initialAmount, FeatureToggles.isUnlimitedCraftOrdersEnabled());
    }

    @Override
    public void broadenedae$setRequestedAmount(AEKey whatToCraft, long amount, boolean enabled) {
        if (whatToCraft == null) {
            return;
        }

        long normalizedAmount = LongCraftOrderSupport.normalizeAmount(amount);
        long displayAmount = Math.min(LongCraftOrderSupport.DEFAULT_MAX_CRAFT_AMOUNT, normalizedAmount);
        this.whatToCraft = whatToCraft;
        this.broadenedae$requestedAmount = normalizedAmount;
        this.broadenedae$longCraftOrderEnabled = enabled;
        this.craftingItem.set(GenericStack.wrapInItemStack(whatToCraft, displayAmount));
    }

    @Override
    public long broadenedae$getRequestedAmount() {
        return this.broadenedae$requestedAmount;
    }

    @Override
    public boolean broadenedae$isLongCraftOrderEnabled() {
        return this.broadenedae$longCraftOrderEnabled;
    }

    @Override
    public void broadenedae$confirmLong(long amount, boolean craftMissingAmount, boolean autoStart) {
        long normalizedAmount = LongCraftOrderSupport.normalizeAmount(amount);
        if (!this.broadenedae$longCraftOrderEnabled) {
            ((CraftAmountMenu) (Object) this).confirm(
                    (int) Math.min(LongCraftOrderSupport.DEFAULT_MAX_CRAFT_AMOUNT, normalizedAmount),
                    craftMissingAmount,
                    autoStart);
            return;
        }

        var menu = (CraftAmountMenu) (Object) this;
        if (menu.isClientSide()) {
            this.broadenedae$ensureLongConfirmActionRegistered();
            ((AEBaseMenuAccessor) this).broadenedae$invokeSendClientAction(
                    BROADENEDAE_ACTION_CONFIRM_LONG,
                    new LongCraftAmountAction(normalizedAmount, craftMissingAmount, autoStart));
            return;
        }

        this.broadenedae$confirmLongServer(normalizedAmount, craftMissingAmount, autoStart);
    }

    @Unique
    private void broadenedae$ensureLongConfirmActionRegistered() {
        var accessor = (AEBaseMenuAccessor) this;
        if (!accessor.broadenedae$getClientActions().containsKey(BROADENEDAE_ACTION_CONFIRM_LONG)) {
            accessor.broadenedae$invokeRegisterClientAction(
                    BROADENEDAE_ACTION_CONFIRM_LONG,
                    LongCraftAmountAction.class,
                    this::broadenedae$handleLongConfirmAction);
        }
    }

    @Unique
    private void broadenedae$handleLongConfirmAction(LongCraftAmountAction action) {
        if (action == null) {
            return;
        }
        this.broadenedae$confirmLongServer(
                LongCraftOrderSupport.normalizeAmount(action.amount),
                action.craftMissingAmount,
                action.autoStart);
    }

    @Unique
    private void broadenedae$confirmLongServer(long requestedAmount, boolean craftMissingAmount, boolean autoStart) {
        if (this.whatToCraft == null) {
            return;
        }

        long remainingAmount = requestedAmount;
        if (craftMissingAmount) {
            Object target = ((CraftAmountMenu) (Object) this).getTarget();
            if (target instanceof IActionHost actionHost) {
                IGridNode node = actionHost.getActionableNode();
                if (node != null && node.getGrid() != null) {
                    long existingAmount = node.getGrid()
                            .getStorageService()
                            .getCachedInventory()
                            .get(this.whatToCraft);
                    remainingAmount = Math.max(0L, requestedAmount - existingAmount);
                }
            }
        }

        MenuLocator locator = ((CraftAmountMenu) (Object) this).getLocator();
        if (locator == null) {
            return;
        }

        Player player = ((CraftAmountMenu) (Object) this).getPlayer();
        if (remainingAmount <= 0L) {
            this.host.returnToMainMenu(player, (CraftAmountMenu) (Object) this);
            return;
        }

        MenuOpener.open(CraftConfirmMenu.TYPE, player, locator);
        if (player.containerMenu instanceof CraftConfirmMenu craftConfirmMenu) {
            craftConfirmMenu.setAutoStart(autoStart);
            if (craftConfirmMenu instanceof LongCraftConfirmMenuBridge bridge) {
                bridge.broadenedae$planJobLong(
                        this.whatToCraft,
                        remainingAmount,
                        CalculationStrategy.REPORT_MISSING_ITEMS);
            } else {
                craftConfirmMenu.planJob(
                        this.whatToCraft,
                        (int) Math.min(LongCraftOrderSupport.DEFAULT_MAX_CRAFT_AMOUNT, remainingAmount),
                        CalculationStrategy.REPORT_MISSING_ITEMS);
            }
            ((CraftAmountMenu) (Object) this).broadcastChanges();
        }
    }
}
