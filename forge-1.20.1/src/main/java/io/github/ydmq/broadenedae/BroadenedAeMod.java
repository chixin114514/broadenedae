package io.github.ydmq.broadenedae;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import io.github.ydmq.broadenedae.client.BroadenedAeClient;
import io.github.ydmq.broadenedae.compat.gtceu.BroadenedAeGtceuConfig;
import io.github.ydmq.broadenedae.content.BroadenedAeContent;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternConfig;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternRuntime;
import io.github.ydmq.broadenedae.content.BroadenedAeItems;
import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;

@Mod(BroadenedAeMod.MOD_ID)
public final class BroadenedAeMod {
    public static final String MOD_ID = "broadenedae";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BroadenedAeMod() {
        var modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, BroadenedAeConfig.COMMON_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, BroadenedAeGtceuConfig.CLIENT_SPEC,
                BroadenedAeMod.MOD_ID + "-gtceu-client.toml");
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, UniversalPatternConfig.CLIENT_SPEC,
                BroadenedAeMod.MOD_ID + "-universal-pattern-client.toml");
        if (FeatureToggles.shouldRegisterUniversalPatternContent()) {
            BroadenedAeItems.ITEMS.register(modBus);
        }
        modBus.addListener(BroadenedAeContent::buildCreativeTabContents);
        modBus.register(BroadenedAeConfig.class);
        modBus.register(BroadenedAeGtceuConfig.class);
        modBus.register(UniversalPatternConfig.class);
        UniversalPatternRuntime.bootstrap();
        LOGGER.info("Long craft orders: takeoverByBroadenedae={}, gtlCoreProvides={}.",
                FeatureToggles.shouldManageLongCraftOrders(), FeatureToggles.isGtlCoreLongCraftProvided());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(BroadenedAeContent::onMissingItemMappings);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> BroadenedAeClient::initialize);
    }
}
