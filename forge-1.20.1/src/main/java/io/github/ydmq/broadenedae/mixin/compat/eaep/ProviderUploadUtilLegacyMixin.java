package io.github.ydmq.broadenedae.mixin.compat.eaep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.RestrictedInputSlot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.eaep.StableUploadSyncHelper;

/**
 * Provider uploads before EAEP 1.6.4 returned a boolean. 1.6.3 introduced the
 * {@code IPatternUploadMenu} overload, so the slot redirects also have to cover
 * the inner method.
 */
@Mixin(targets = "com.extendedae_plus.util.uploadPattern.ProviderUploadUtil", remap = false)
abstract class ProviderUploadUtilLegacyMixin {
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

    @Redirect(method = {
            "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;I)Z",
            "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lcom/extendedae_plus/api/upload/IPatternUploadMenu;I)Z"
    }, at = @At(value = "INVOKE", target = "Lappeng/menu/slot/RestrictedInputSlot;m_7993_()Lnet/minecraft/world/item/ItemStack;"),
            require = 0)
    private static ItemStack broadenedae$useCopyForIndexedProviderUpload(RestrictedInputSlot encodedPatternSlot) {
        ItemStack originalStack = encodedPatternSlot.getItem();
        return originalStack == null ? ItemStack.EMPTY : originalStack.copy();
    }

    @Redirect(method = {
            "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;I)Z",
            "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lcom/extendedae_plus/api/upload/IPatternUploadMenu;I)Z"
    }, at = @At(value = "INVOKE", target = "Lappeng/menu/slot/RestrictedInputSlot;m_5852_(Lnet/minecraft/world/item/ItemStack;)V"),
            require = 0)
    private static void broadenedae$skipIndexedProviderSlotOverwrite(RestrictedInputSlot encodedPatternSlot,
            ItemStack stack) {
    }

    @Redirect(method = "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lcom/extendedae_plus/api/upload/IPatternUploadMenu;I)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;m_7993_()Lnet/minecraft/world/item/ItemStack;"),
            require = 0)
    private static ItemStack broadenedae$useCopyForIndexedProviderUploadMenuSlot(
            net.minecraft.world.inventory.Slot encodedPatternSlot) {
        ItemStack originalStack = encodedPatternSlot.getItem();
        return originalStack == null ? ItemStack.EMPTY : originalStack.copy();
    }

    @Redirect(method = "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lcom/extendedae_plus/api/upload/IPatternUploadMenu;I)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;m_5852_(Lnet/minecraft/world/item/ItemStack;)V"),
            require = 0)
    private static void broadenedae$skipIndexedProviderMenuSlotOverwrite(
            net.minecraft.world.inventory.Slot encodedPatternSlot, ItemStack stack) {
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
        if (cir.getReturnValueZ()) {
            StableUploadSyncHelper.clearAnyEncodedPatternSlotAndBroadcast(menu, "EAEP indexed provider upload");
        }
    }
}
