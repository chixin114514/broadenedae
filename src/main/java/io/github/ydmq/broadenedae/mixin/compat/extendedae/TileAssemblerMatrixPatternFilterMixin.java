package io.github.ydmq.broadenedae.mixin.compat.extendedae;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.inventories.InternalInventory;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import net.minecraft.world.item.ItemStack;

/**
 * ExtendedAE 装配矩阵样板仓的插入过滤器要求物品必须是 {@code EncodedPatternItem}，
 * 这会把万能样板(合成)挡在解码检查之前。这里对合成万能样板直接放行，
 * 其合法性仍由解码/展开路径兜底。
 */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.common.tileentities.matrix.TileAssemblerMatrixPattern$Filter",
        remap = false)
abstract class TileAssemblerMatrixPatternFilterMixin {
    @Inject(method = "allowInsert(Lappeng/api/inventories/InternalInventory;ILnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void broadenedae$allowCraftingWildcard(InternalInventory inventory, int slot, ItemStack stack,
            CallbackInfoReturnable<Boolean> cir) {
        if (UniversalPatternSupport.isCraftingWildcardPattern(stack)) {
            cir.setReturnValue(true);
        }
    }
}
