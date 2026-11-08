package io.github.ydmq.broadenedae.mixin.compat.eaep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.menu.me.items.PatternEncodingTermMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.eaep.StableUploadSyncHelper;

/**
 * NeoForge EAEP before 1.6.4 kept matrix uploads in the combined
 * {@code ExtendedAEPatternUploadUtil}.
 */
@Mixin(targets = "com.extendedae_plus.util.uploadPattern.ExtendedAEPatternUploadUtil", remap = false)
abstract class MatrixUploadUtilLegacyMixin {
    @Unique
    private static final ThreadLocal<ItemStack> broadenedae$matrixUploadStackCopy = new ThreadLocal<>();

    @Inject(method = "uploadFromEncodingMenuToMatrix(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;)Z",
            at = @At("HEAD"))
    private static void broadenedae$captureMatrixUpload(ServerPlayer player, PatternEncodingTermMenu menu,
            CallbackInfoReturnable<Boolean> cir) {
        ItemStack originalStack = StableUploadSyncHelper.getEncodedPatternStack(menu);
        broadenedae$matrixUploadStackCopy
                .set(originalStack == null || originalStack.isEmpty() ? ItemStack.EMPTY : originalStack.copy());
    }

    @Inject(method = "uploadFromEncodingMenuToMatrix(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;)Z",
            at = @At("RETURN"))
    private static void broadenedae$syncMatrixUpload(ServerPlayer player, PatternEncodingTermMenu menu,
            CallbackInfoReturnable<Boolean> cir) {
        ItemStack uploadStack = broadenedae$matrixUploadStackCopy.get();
        broadenedae$matrixUploadStackCopy.remove();
        if (!cir.getReturnValueZ() || uploadStack == null || uploadStack.isEmpty()
                || !PatternDetailsHelper.isEncodedPattern(uploadStack)) {
            return;
        }

        StableUploadSyncHelper.syncEncodedPatternSlotAfterMatrixUpload(player,
                StableUploadSyncHelper.getEncodedPatternSlot(menu), uploadStack, "EAEP base matrix upload");
    }
}
