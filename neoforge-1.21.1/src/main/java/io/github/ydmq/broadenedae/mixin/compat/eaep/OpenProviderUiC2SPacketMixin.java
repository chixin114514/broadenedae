package io.github.ydmq.broadenedae.mixin.compat.eaep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.menu.me.items.PatternEncodingTermMenu;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import io.github.ydmq.broadenedae.compat.eaep.PendingTerminalReopenContext;

@Mixin(value = com.extendedae_plus.network.OpenProviderUiC2SPacket.class, remap = false)
abstract class OpenProviderUiC2SPacketMixin {
    @Inject(method = "handle(Lcom/extendedae_plus/network/OpenProviderUiC2SPacket;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At("HEAD"), remap = false)
    private static void broadenedae$capturePatternTerminalContext(
            com.extendedae_plus.network.OpenProviderUiC2SPacket packet, IPayloadContext context,
            CallbackInfo ci) {
        if (context == null) {
            return;
        }

        if (context.player() instanceof ServerPlayer player
                && player.containerMenu instanceof PatternEncodingTermMenu menu) {
            PendingTerminalReopenContext.capture(player, menu, "EAEP open provider UI");
        }
    }
}
