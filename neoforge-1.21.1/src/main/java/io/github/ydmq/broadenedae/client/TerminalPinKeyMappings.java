package io.github.ydmq.broadenedae.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.glfw.GLFW;

import io.github.ydmq.broadenedae.BroadenedAeMod;

@EventBusSubscriber(modid = BroadenedAeMod.MOD_ID, value = Dist.CLIENT)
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
