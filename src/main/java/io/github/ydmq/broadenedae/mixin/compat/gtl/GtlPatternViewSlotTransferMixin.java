package io.github.ydmq.broadenedae.mixin.compat.gtl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import net.minecraft.world.item.ItemStack;

@Pseudo
@Mixin(targets = "com.lowdragmc.lowdraglib.gui.widget.SlotWidget$WidgetSlotItemTransfer", remap = false)
abstract class GtlPatternViewSlotTransferMixin {
    private static final String GTL_PATTERN_VIEW_TRANSFER =
            "org.gtlcore.gtlcore.integration.ae2.widget.AEPatternViewExtendSlotWidget$ExtendWidgetSlotItemTransfer";

    @Inject(method = {
            "m_5857_(Lnet/minecraft/world/item/ItemStack;)Z",
            "mayPlace(Lnet/minecraft/world/item/ItemStack;)Z"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private void broadenedae$allowWildcardPatternInGtlPatternView(ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (!GTL_PATTERN_VIEW_TRANSFER.equals(this.getClass().getName())
                || !UniversalPatternSupport.isWildcardPattern(stack)
                || WildcardPatternLogic.on(stack).getMode() == WildcardPatternMode.CRAFTING) {
            return;
        }
        cir.setReturnValue(true);
    }
}
