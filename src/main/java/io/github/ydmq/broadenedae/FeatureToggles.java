package io.github.ydmq.broadenedae;

import net.minecraftforge.fml.ModList;

import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;

public final class FeatureToggles {
    private FeatureToggles() {
    }

    public static boolean isAe2AllPrimaryEnabled() {
        return BroadenedAeConfig.ae2AllPrimaryEnabled();
    }

    public static boolean isSelectablePrimaryOutputEnabled() {
        return isAe2AllPrimaryEnabled()
                && BroadenedAeConfig.mode() == io.github.ydmq.broadenedae.core.primaryoutput.PrimaryOutputMode.SELECTABLE_OUTPUTS_PRIMARY;
    }

    public static boolean isAe2StableChanceEnabled() {
        return BroadenedAeConfig.ae2StableChanceEnabled();
    }

    public static boolean isUniversalPatternEnabled() {
        return BroadenedAeConfig.universalPatternEnabled() && ModList.get().isLoaded("gtceu");
    }

    public static boolean shouldRegisterUniversalPatternContent() {
        return isUniversalPatternEnabled();
    }

    public static boolean isUnlimitedCraftOrdersEnabled() {
        return BroadenedAeConfig.unlimitedCraftOrdersEnabled();
    }

    public static boolean isTerminalPinEnabled() {
        return BroadenedAeConfig.terminalPinEnabled();
    }
}
