package io.github.ydmq.broadenedae;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

import io.github.ydmq.broadenedae.compat.gtceu.BroadenedAeGtceuConfig;
import io.github.ydmq.broadenedae.content.BroadenedAeContent;
import io.github.ydmq.broadenedae.content.BroadenedAeItems;
import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternConfig;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternRuntime;

@Mod(BroadenedAeMod.MOD_ID)
public final class BroadenedAeMod {
    public static final String MOD_ID = "broadenedae";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BroadenedAeMod(IEventBus modBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, BroadenedAeConfig.COMMON_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, BroadenedAeGtceuConfig.CLIENT_SPEC,
                BroadenedAeMod.MOD_ID + "-gtceu-client.toml");
        modContainer.registerConfig(ModConfig.Type.CLIENT, UniversalPatternConfig.CLIENT_SPEC,
                BroadenedAeMod.MOD_ID + "-universal-pattern-client.toml");
        // Registration stays gated on GTCEu presence: BroadenedAeItems references GTCEu's
        // ComponentItem, so loading the class without GTCEu would fail class resolution.
        // The legacy item-id aliases live in that class' static initializer, which therefore
        // only runs when the universal pattern content is actually available.
        if (FeatureToggles.shouldRegisterUniversalPatternContent()) {
            BroadenedAeItems.ITEMS.register(modBus);
        }
        modBus.addListener(BroadenedAeContent::buildCreativeTabContents);
        modBus.register(BroadenedAeConfig.class);
        modBus.register(BroadenedAeGtceuConfig.class);
        modBus.register(UniversalPatternConfig.class);
        UniversalPatternRuntime.bootstrap();
    }
}
