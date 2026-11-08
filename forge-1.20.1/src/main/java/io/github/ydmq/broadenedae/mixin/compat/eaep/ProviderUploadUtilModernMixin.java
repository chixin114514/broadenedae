package io.github.ydmq.broadenedae.mixin.compat.eaep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.menu.me.items.PatternEncodingTermMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.eaep.StableUploadSyncHelper;

/**
 * EAEP 1.6.4 replaced the boolean provider-upload result with
 * {@code UploadOutcome}. {@code ProviderUploadUtil} kept the same class name on
 * both loaders, but the slot type behind the entry point changed from
 * {@code RestrictedInputSlot} to {@code Slot}.
 */
@Mixin(targets = "com.extendedae_plus.util.uploadPattern.ProviderUploadUtil", remap = false)
abstract class ProviderUploadUtilModernMixin {
    private static final String PROVIDER_METHOD =
            "uploadFromEncodingMenuToProvider(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;J)Lcom/extendedae_plus/util/uploadPattern/ProviderUploadUtil$UploadOutcome;";
    private static final String PROVIDER_MENU_METHOD =
            "uploadFromEncodingMenuToProvider(Lnet/minecraft/server/level/ServerPlayer;Lcom/extendedae_plus/api/upload/IPatternUploadMenu;J)Lcom/extendedae_plus/util/uploadPattern/ProviderUploadUtil$UploadOutcome;";
    private static final String INDEXED_PROVIDER_METHOD =
            "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lappeng/menu/me/items/PatternEncodingTermMenu;I)Lcom/extendedae_plus/util/uploadPattern/ProviderUploadUtil$UploadOutcome;";
    private static final String INDEXED_PROVIDER_MENU_METHOD =
            "uploadFromEncodingMenuToProviderByIndex(Lnet/minecraft/server/level/ServerPlayer;Lcom/extendedae_plus/api/upload/IPatternUploadMenu;I)Lcom/extendedae_plus/util/uploadPattern/ProviderUploadUtil$UploadOutcome;";

    @Inject(method = PROVIDER_METHOD, at = @At("HEAD"))
    private static void broadenedae$prepareStableProviderUpload(ServerPlayer player, PatternEncodingTermMenu menu,
            long providerId, CallbackInfoReturnable<?> cir) {
        StableUploadSyncHelper.ensurePendingStableMetadataOnEncodedPattern(menu, "EAEP provider upload");
        StableUploadSyncHelper.scheduleClearAfterVisibleProviderInsert(player, menu, "EAEP provider upload");
    }

    @Inject(method = INDEXED_PROVIDER_METHOD, at = @At("HEAD"))
    private static void broadenedae$prepareStableIndexedProviderUpload(ServerPlayer player,
            PatternEncodingTermMenu menu, int providerIndex, CallbackInfoReturnable<?> cir) {
        StableUploadSyncHelper.ensurePendingStableMetadataOnEncodedPattern(menu, "EAEP indexed provider upload");
        StableUploadSyncHelper.scheduleClearAfterVisibleProviderInsert(player, menu, "EAEP indexed provider upload");
    }

    @Redirect(method = {
            PROVIDER_METHOD,
            PROVIDER_MENU_METHOD,
            INDEXED_PROVIDER_METHOD,
            INDEXED_PROVIDER_MENU_METHOD
    }, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;m_7993_()Lnet/minecraft/world/item/ItemStack;"),
            require = 0)
    private static ItemStack broadenedae$useCopyForProviderUpload(Slot encodedPatternSlot) {
        ItemStack originalStack = encodedPatternSlot.getItem();
        return originalStack == null ? ItemStack.EMPTY : originalStack.copy();
    }

    @Redirect(method = {
            PROVIDER_METHOD,
            PROVIDER_MENU_METHOD,
            INDEXED_PROVIDER_METHOD,
            INDEXED_PROVIDER_MENU_METHOD
    }, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;m_5852_(Lnet/minecraft/world/item/ItemStack;)V"),
            require = 0)
    private static void broadenedae$skipProviderSlotOverwrite(Slot encodedPatternSlot, ItemStack stack) {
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

    @Inject(method = PROVIDER_METHOD, at = @At("RETURN"))
    private static void broadenedae$syncStableProviderUpload(ServerPlayer player, PatternEncodingTermMenu menu,
            long providerId, CallbackInfoReturnable<?> cir) {
        if (broadenedae$succeeded(cir.getReturnValue())) {
            StableUploadSyncHelper.clearAnyEncodedPatternSlotAndBroadcast(menu, "EAEP provider upload");
        }
    }

    @Inject(method = INDEXED_PROVIDER_METHOD, at = @At("RETURN"))
    private static void broadenedae$syncStableIndexedProviderUpload(ServerPlayer player,
            PatternEncodingTermMenu menu, int providerIndex, CallbackInfoReturnable<?> cir) {
        if (broadenedae$succeeded(cir.getReturnValue())) {
            StableUploadSyncHelper.clearAnyEncodedPatternSlotAndBroadcast(menu, "EAEP indexed provider upload");
        }
    }

    private static boolean broadenedae$succeeded(Object outcome) {
        return outcome instanceof Enum<?> value && "SUCCESS".equals(value.name());
    }
}
