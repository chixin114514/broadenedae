package io.github.ydmq.broadenedae.core.universalpattern;

import appeng.api.crafting.PatternDetailsHelper;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;
import net.minecraftforge.common.MinecraftForge;

public final class UniversalPatternRuntime {
    private static boolean decoderRegistered;

    private UniversalPatternRuntime() {
    }

    public static synchronized void bootstrap() {
        if (decoderRegistered || !FeatureToggles.isUniversalPatternEnabled()) {
            return;
        }
        PatternDetailsHelper.registerDecoder(UniversalPatternDecoder.INSTANCE);
        MinecraftForge.EVENT_BUS.register(WildcardPatternCompileService.class);
        decoderRegistered = true;
        BroadenedAeMod.LOGGER.info("Registered AE2 universal pattern decoder.");
    }
}
