package io.github.ydmq.broadenedae.mixin.compat.eaep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.menu.slot.RestrictedInputSlot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.eaep.StableUploadSyncHelper;

/**
 * EAEP 1.5.5 and later added the matrix target and slot index to the completion
 * helper. The descriptor stayed stable through 1.6.4, including the 1.6.4
 * provider result-type change.
 */
@Mixin(targets = "com.extendedae_plus.util.uploadPattern.MatrixUploadUtil", remap = false)
abstract class MatrixUploadUtilSixArgMixin {
    @Unique
    private static final ThreadLocal<ItemStack> broadenedae$matrixUploadStackCopy = new ThreadLocal<>();

    @Inject(method = "completeUploadSuccess(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/slot/RestrictedInputSlot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lcom/extendedae_plus/util/uploadPattern/MatrixUploadUtil$MatrixInventoryTarget;I)V",
            at = @At("HEAD"))
    private static void broadenedae$captureMatrixUpload(ServerPlayer player, RestrictedInputSlot encodedPatternSlot,
            ItemStack originalStack, ItemStack remainder,
            com.extendedae_plus.util.uploadPattern.MatrixUploadUtil.MatrixInventoryTarget matrixTarget,
            int changedSlot, CallbackInfo ci) {
        broadenedae$matrixUploadStackCopy
                .set(originalStack == null || originalStack.isEmpty() ? ItemStack.EMPTY : originalStack.copy());
    }

    @Inject(method = "completeUploadSuccess(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/slot/RestrictedInputSlot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Lcom/extendedae_plus/util/uploadPattern/MatrixUploadUtil$MatrixInventoryTarget;I)V",
            at = @At("TAIL"))
    private static void broadenedae$syncMatrixUpload(ServerPlayer player, RestrictedInputSlot encodedPatternSlot,
            ItemStack originalStack, ItemStack remainder,
            com.extendedae_plus.util.uploadPattern.MatrixUploadUtil.MatrixInventoryTarget matrixTarget,
            int changedSlot, CallbackInfo ci) {
        ItemStack uploadStack = broadenedae$matrixUploadStackCopy.get();
        broadenedae$matrixUploadStackCopy.remove();
        if (uploadStack == null || uploadStack.isEmpty() || !PatternDetailsHelper.isEncodedPattern(uploadStack)) {
            return;
        }

        StableUploadSyncHelper.syncEncodedPatternSlotAfterMatrixUpload(player, encodedPatternSlot, uploadStack,
                "EAEP base matrix upload");
    }
}
