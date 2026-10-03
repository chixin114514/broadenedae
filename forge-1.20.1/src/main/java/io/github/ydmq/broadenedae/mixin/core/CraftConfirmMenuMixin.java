package io.github.ydmq.broadenedae.mixin.core;

import java.util.List;
import java.util.concurrent.Future;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSimulationRequester;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.ISubMenuHost;
import appeng.helpers.IMenuCraftingPacket;
import appeng.menu.guisync.GuiSync;
import appeng.menu.me.crafting.CraftConfirmMenu;
import io.github.ydmq.broadenedae.core.crafting.LongCraftConfirmMenuBridge;
import io.github.ydmq.broadenedae.core.crafting.LongCraftOrderSupport;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

@Mixin(value = CraftConfirmMenu.class, remap = false)
abstract class CraftConfirmMenuMixin implements LongCraftConfirmMenuBridge {
    @Shadow
    private AEKey whatToCraft;

    @Shadow
    private int amount;

    @Shadow
    private Future<ICraftingPlan> job;

    @Shadow
    private ICraftingPlan result;

    @Shadow
    @Final
    private ISubMenuHost host;

    @Shadow
    private List<IMenuCraftingPacket.AutoCraftEntry> autoCraftingQueue;

    // See CraftAmountMenuMixin: GuiSync ids are unique per menu class hierarchy, and GTLCore 1.2.3.2
    // claims 100-102 on this very menu (gtlcore$missingCraftAvailable/planningFailure/submitting),
    // so 102 here used to collide and made every CraftConfirmMenu construction throw.
    @GuiSync(202)
    @Unique
    private long broadenedae$requestedAmount = 1L;

    @Override
    public boolean broadenedae$planJobLong(AEKey whatToCraft, long amount, CalculationStrategy strategy) {
        if (this.job != null) {
            this.job.cancel(true);
        }

        var menu = (CraftConfirmMenu) (Object) this;
        long normalizedAmount = LongCraftOrderSupport.normalizeAmount(amount);

        this.result = null;
        menu.clearError();
        this.whatToCraft = whatToCraft;
        this.amount = (int) Math.min(LongCraftOrderSupport.DEFAULT_MAX_CRAFT_AMOUNT, normalizedAmount);
        this.broadenedae$requestedAmount = normalizedAmount;

        Object target = menu.getTarget();
        if (!(target instanceof IActionHost actionHost)) {
            return false;
        }

        IGridNode gridNode = actionHost.getActionableNode();
        IGrid grid = gridNode != null ? gridNode.getGrid() : null;
        if (grid == null) {
            return false;
        }

        ICraftingService craftingService = grid.getCraftingService();
        Player player = menu.getPlayer();
        IActionSource actionSource = IActionSource.ofPlayer(player, actionHost);
        ICraftingSimulationRequester requester = new ICraftingSimulationRequester() {
            @Override
            public IActionSource getActionSource() {
                return actionSource;
            }

            @Override
            public IGridNode getGridNode() {
                return gridNode;
            }
        };

        this.job = craftingService.beginCraftingCalculation(
                player.level(),
                requester,
                whatToCraft,
                normalizedAmount,
                strategy);
        return true;
    }

    @Inject(method = "replan", at = @At("HEAD"), cancellable = true)
    private void broadenedae$replanLongAmount(CallbackInfo ci) {
        var menu = (CraftConfirmMenu) (Object) this;
        if (menu.isClientSide()
                || this.broadenedae$requestedAmount <= LongCraftOrderSupport.DEFAULT_MAX_CRAFT_AMOUNT
                || this.whatToCraft == null) {
            return;
        }

        menu.clearError();
        if (!this.broadenedae$planJobLong(this.whatToCraft, this.broadenedae$requestedAmount, CalculationStrategy.CRAFT_LESS)) {
            menu.goBack();
        }
        ci.cancel();
    }

    @Inject(method = "goBack", at = @At("HEAD"), cancellable = true)
    private void broadenedae$restoreLongAmountMenu(CallbackInfo ci) {
        if (this.broadenedae$requestedAmount <= LongCraftOrderSupport.DEFAULT_MAX_CRAFT_AMOUNT
                || this.whatToCraft == null
                || this.autoCraftingQueue != null && !this.autoCraftingQueue.isEmpty()) {
            return;
        }

        var menu = (CraftConfirmMenu) (Object) this;
        if (!(menu.getPlayer() instanceof ServerPlayer serverPlayer)) {
            return;
        }

        menu.clearError();
        LongCraftOrderSupport.openCraftAmountMenu(
                serverPlayer,
                menu.getLocator(),
                this.whatToCraft,
                this.broadenedae$requestedAmount);
        ci.cancel();
    }
}
