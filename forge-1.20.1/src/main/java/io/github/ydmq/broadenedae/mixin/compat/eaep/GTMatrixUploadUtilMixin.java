package io.github.ydmq.broadenedae.mixin.compat.eaep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.menu.slot.RestrictedInputSlot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.eaep.StableUploadSyncHelper;

// Optional target: extendedae_plus_gtladd may be absent at compile time; runtime is gated by
// BroadenedAeEaepMixinPlugin.
@Pseudo
@Mixin(targets = "com.extendedae_plus_gtladd.util.uploadPattern.GTMatrixUploadUtil", remap = false)
abstract class GTMatrixUploadUtilMixin {
    @Unique
    private static final ThreadLocal<ItemStack> broadenedae$matrixUploadStackCopy = new ThreadLocal<>();

    @Inject(method = "completeUploadSuccess(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/slot/RestrictedInputSlot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"))
    private static void broadenedae$captureStableMatrixUpload(ServerPlayer player,
            RestrictedInputSlot encodedPatternSlot, ItemStack originalStack, ItemStack remainder, CallbackInfo ci) {
        broadenedae$matrixUploadStackCopy
                .set(originalStack == null || originalStack.isEmpty() ? ItemStack.EMPTY : originalStack.copy());
    }

    @Inject(method = "completeUploadSuccess(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/slot/RestrictedInputSlot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("TAIL"))
    private static void broadenedae$syncStableMatrixUpload(ServerPlayer player, RestrictedInputSlot encodedPatternSlot,
            ItemStack originalStack, ItemStack remainder, CallbackInfo ci) {
        ItemStack uploadStack = broadenedae$matrixUploadStackCopy.get();
        broadenedae$matrixUploadStackCopy.remove();
        if (uploadStack == null || uploadStack.isEmpty() || !PatternDetailsHelper.isEncodedPattern(uploadStack)) {
            return;
        }

        StableUploadSyncHelper.syncEncodedPatternSlotAfterMatrixUpload(player, encodedPatternSlot, uploadStack,
                "EAEP GT matrix upload");
    }
}
