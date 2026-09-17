package io.github.ydmq.broadenedae.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;

/**
 * Client-only entry point. A separate {@code @Mod} class (rather than a DistExecutor hop) is
 * required because FML 4 removed {@code DistExecutor.unsafeRunWhenOn}.
 */
@Mod(value = BroadenedAeMod.MOD_ID, dist = Dist.CLIENT)
public final class BroadenedAeClient {
    public BroadenedAeClient(ModContainer modContainer) {
        // On a multiplayer client no server runs in-process, so the NBT bridges need the client
        // level's registry access to serialize datapack-registry components.
        ItemStackData.setClientRegistryProvider(() -> {
            var level = Minecraft.getInstance().level;
            return level == null ? null : level.registryAccess();
        });
        modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                (container, parent) -> new BroadenedAeConfigScreen(parent));
        AeTerminalViewBatchingSupport.initialize();
    }
}
