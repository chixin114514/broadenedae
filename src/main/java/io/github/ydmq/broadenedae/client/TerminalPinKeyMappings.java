package io.github.ydmq.broadenedae.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import io.github.ydmq.broadenedae.BroadenedAeMod;

@Mod.EventBusSubscriber(modid = BroadenedAeMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TerminalPinKeyMappings {
    public static final KeyMapping PIN_TERMINAL_ITEM = new KeyMapping(
            "key.broadenedae.pin_terminal_item",
            KeyConflictContext.GUI,
            InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_LEFT_ALT),
            "key.categories.broadenedae");

    private TerminalPinKeyMappings() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(PIN_TERMINAL_ITEM);
    }
}
