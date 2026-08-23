package io.github.ydmq.broadenedae.mixin.compat.gtl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * GTLCore 分子操纵者的样板插入过滤 {@code AEUtils.molecularFilter} 只认 AE2 原生
 * {@code CraftingPatternItem} 等物品类，会把万能样板(合成)挡在门外。
 * 这里对合成万能样板放行；每条展开配方的可执行性由
 * {@link GTLMolecularAssemblerIOPartMachineMixin} 的逐配方转换兜底。
 */
@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.integration.ae2.AEUtils", remap = false)
abstract class GtlAeUtilsMolecularFilterMixin {
    @Inject(method = "molecularFilter(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void broadenedae$allowCraftingWildcard(ItemStack stack, Level level,
            CallbackInfoReturnable<Boolean> cir) {
        if (UniversalPatternSupport.isCraftingWildcardPattern(stack)) {
            cir.setReturnValue(true);
        }
    }
}
