package io.github.ydmq.broadenedae.mixin.compat.eaep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.RestrictedInputSlot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.eaep.StableUploadSyncHelper;

@Mixin(value = com.extendedae_plus.util.uploadPattern.ExtendedAEPatternUploadUtil.class, remap = false)
abstract class ProviderUploadUtilMixin {
    @Unique
    private static final ThreadLocal<ItemStack> broadenedae$providerUploadStackCopy = new ThreadLocal<>();

    @Inject(method = "uploadFromEncodingMenuToProvider(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;J)Z",
            at = @At("HEAD"))
    private static void broadenedae$prepareStableProviderUpload(ServerPlayer player, PatternEncodingTermMenu menu,
            long providerId, CallbackInfoReturnable<Boolean> cir) {
        StableUploadSyncHelper.ensurePendingStableMetadataOnEncodedPattern(menu, "EAEP provider upload");
        StableUploadSyncHelper.scheduleClearAfterVisibleProviderInsert(player, menu, "EAEP provider upload");
    }

    @Inject(method = "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;I)Z",
            at = @At("HEAD"))
    private static void broadenedae$prepareStableIndexedProviderUpload(ServerPlayer player,
            PatternEncodingTermMenu menu, int providerIndex, CallbackInfoReturnable<Boolean> cir) {
        StableUploadSyncHelper.ensurePendingStableMetadataOnEncodedPattern(menu, "EAEP indexed provider upload");
        StableUploadSyncHelper.scheduleClearAfterVisibleProviderInsert(player, menu, "EAEP indexed provider upload");
    }

    @Redirect(method = "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;I)Z",
            at = @At(value = "INVOKE", target = "Lappeng/menu/slot/RestrictedInputSlot;getItem()Lnet/minecraft/world/item/ItemStack;"),
            require = 1)
    private static ItemStack broadenedae$useCopyForIndexedProviderUpload(RestrictedInputSlot encodedPatternSlot) {
        ItemStack originalStack = encodedPatternSlot.getItem();
        ItemStack copiedStack = originalStack == null ? ItemStack.EMPTY : originalStack.copy();
        broadenedae$providerUploadStackCopy.set(copiedStack);
        return copiedStack;
    }

    @Redirect(method = "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;I)Z",
            at = @At(value = "INVOKE", target = "Lappeng/menu/slot/RestrictedInputSlot;set(Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private static void broadenedae$skipIndexedProviderSlotOverwrite(RestrictedInputSlot encodedPatternSlot,
            ItemStack stack) {
        broadenedae$providerUploadStackCopy.remove();
    }

    @Inject(method = "uploadPatternToProvider(Lnet/minecraft/server/level/ServerPlayer;IJ)Z", at = @At("RETURN"))
    private static void broadenedae$syncStableInventoryProviderUpload(ServerPlayer player, int slot,
            long providerId, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || player == null) {
            return;
        }

        if (player.containerMenu instanceof PatternEncodingTermMenu menu) {
            StableUploadSyncHelper.clearAnyEncodedPatternSlotAndBroadcast(menu, "EAEP player-inventory provider upload");
        }
    }

    @Inject(method = "uploadFromEncodingMenuToProvider(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;J)Z",
            at = @At("RETURN"))
    private static void broadenedae$syncStableProviderUpload(ServerPlayer player, PatternEncodingTermMenu menu,
            long providerId, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            StableUploadSyncHelper.clearAnyEncodedPatternSlotAndBroadcast(menu, "EAEP provider upload");
        }
    }

    @Inject(method = "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;I)Z",
            at = @At("RETURN"))
    private static void broadenedae$syncStableIndexedProviderUpload(ServerPlayer player,
            PatternEncodingTermMenu menu, int providerIndex, CallbackInfoReturnable<Boolean> cir) {
        broadenedae$providerUploadStackCopy.remove();
        if (cir.getReturnValueZ()) {
            StableUploadSyncHelper.clearAnyEncodedPatternSlotAndBroadcast(menu, "EAEP indexed provider upload");
        }
    }
}
