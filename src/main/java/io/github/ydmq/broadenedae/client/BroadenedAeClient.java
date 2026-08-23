package io.github.ydmq.broadenedae.client;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

public final class BroadenedAeClient {
    private BroadenedAeClient() {
    }

    public static void initialize() {
        registerConfigScreen();
        AeTerminalViewBatchingSupport.initialize();
    }

    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory(
                        (minecraft, parent) -> new BroadenedAeConfigScreen(parent)));
    }
}
