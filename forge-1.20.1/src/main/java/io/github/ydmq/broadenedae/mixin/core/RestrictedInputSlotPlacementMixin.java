package io.github.ydmq.broadenedae.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.menu.slot.RestrictedInputSlot;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import net.minecraft.world.item.ItemStack;

@Mixin(value = RestrictedInputSlot.class)
abstract class RestrictedInputSlotPlacementMixin {
    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void broadenedae$allowWildcardPattern(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (UniversalPatternSupport.isWildcardPattern(stack)) {
            cir.setReturnValue(true);
        }
    }
}
