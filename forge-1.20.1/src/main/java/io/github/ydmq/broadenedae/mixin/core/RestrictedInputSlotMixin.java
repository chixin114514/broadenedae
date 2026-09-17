package io.github.ydmq.broadenedae.mixin.core;

// client-only display mixin

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.crafting.pattern.EncodedPatternItem;
import appeng.menu.slot.RestrictedInputSlot;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternPrimaryOutputs;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternPreviewHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

@Mixin(value = RestrictedInputSlot.class, remap = false)
abstract class RestrictedInputSlotClientMixin {
    @Inject(method = "getDisplayStack", at = @At("RETURN"), cancellable = true)
    private void broadenedae$preservePatternBadgeDisplay(CallbackInfoReturnable<ItemStack> cir) {
        var patternStack = ((RestrictedInputSlot) (Object) this).getItem();
        if (patternStack == null || patternStack.isEmpty()) {
            return;
        }

        var level = Minecraft.getInstance().level;
        if (UniversalPatternSupport.isWildcardPattern(patternStack)) {
            var preview = WildcardPatternPreviewHelper.getDisplayStack(patternStack, level);
            if (!preview.isEmpty()) {
                cir.setReturnValue(preview);
            }
            return;
        }

        var displayStack = cir.getReturnValue();
        if (displayStack == null || displayStack.isEmpty() || !(patternStack.getItem() instanceof EncodedPatternItem)
                || !PatternPrimaryOutputs.isMultiPrimaryPattern(patternStack, level)) {
            return;
        }

        cir.setReturnValue(PatternPrimaryOutputs.markDisplayStack(displayStack));
    }
}
