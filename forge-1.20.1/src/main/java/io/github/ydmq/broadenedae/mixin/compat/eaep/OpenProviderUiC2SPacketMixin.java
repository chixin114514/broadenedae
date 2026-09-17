package io.github.ydmq.broadenedae.mixin.compat.eaep;

import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.menu.me.items.PatternEncodingTermMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import io.github.ydmq.broadenedae.compat.eaep.PendingTerminalReopenContext;

@Mixin(value = com.extendedae_plus.network.provider.OpenProviderUiC2SPacket.class, remap = false)
abstract class OpenProviderUiC2SPacketMixin {
    @Inject(method = "handle(Lcom/extendedae_plus/network/provider/OpenProviderUiC2SPacket;Ljava/util/function/Supplier;)V",
            at = @At("HEAD"), remap = false)
    private static void broadenedae$capturePatternTerminalContext(
            com.extendedae_plus.network.provider.OpenProviderUiC2SPacket packet, Supplier<?> contextSupplier,
            CallbackInfo ci) {
        Object suppliedContext = contextSupplier == null ? null : contextSupplier.get();
        if (!(suppliedContext instanceof NetworkEvent.Context networkContext)) {
            return;
        }

        ServerPlayer player = networkContext.getSender();
        if (player == null) {
            return;
        }

        if (player.containerMenu instanceof PatternEncodingTermMenu menu) {
            PendingTerminalReopenContext.capture(player, menu, "EAEP open provider UI");
        }
    }
}
