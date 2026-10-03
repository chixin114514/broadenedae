package io.github.ydmq.broadenedae;

import net.minecraftforge.fml.ModList;

import io.github.ydmq.broadenedae.core.primaryoutput.BroadenedAeConfig;

public final class FeatureToggles {
    /**
     * GTLCore 1.2.3.2+ ships its own long-amount craft flow: {@code CraftAmountScreenMixin} injects into
     * {@code CraftAmountScreen#confirm} (HEAD, cancellable) exactly where we do, plus
     * {@code CraftAmountMenuMixin}/{@code CraftConfirmMenuMixin} and the {@code ILongCraftAmountMenu} contract.
     * Both takeovers fire, both send a client action, and the server-side menu open races itself — the
     * "next page" button then does nothing. Detect it by class presence and yield the whole takeover.
     */
    private static final boolean GTL_CORE_LONG_CRAFT_PRESENT = broadenedae$detectGtlCoreLongCraft();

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

    /**
     * Whether broadenedae should own the long-amount craft GUI/server flow. False when GTLCore already
     * provides it, so the two takeovers never fight over {@code CraftAmountScreen#confirm}.
     */
    public static boolean shouldManageLongCraftOrders() {
        return isUnlimitedCraftOrdersEnabled() && !isGtlCoreLongCraftProvided();
    }

    public static boolean isGtlCoreLongCraftProvided() {
        return GTL_CORE_LONG_CRAFT_PRESENT;
    }

    private static boolean broadenedae$detectGtlCoreLongCraft() {
        try {
            Class.forName("org.gtlcore.gtlcore.integration.ae2.common.ILongCraftAmountMenu", false,
                    FeatureToggles.class.getClassLoader());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isTerminalPinEnabled() {
        return BroadenedAeConfig.terminalPinEnabled();
    }
}
