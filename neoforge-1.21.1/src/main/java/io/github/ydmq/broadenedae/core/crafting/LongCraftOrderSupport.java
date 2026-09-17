package io.github.ydmq.broadenedae.core.crafting;

import appeng.api.stacks.AEKey;
import appeng.menu.locator.MenuHostLocator;
import appeng.menu.me.crafting.CraftAmountMenu;
import io.github.ydmq.broadenedae.FeatureToggles;
import net.minecraft.server.level.ServerPlayer;

public final class LongCraftOrderSupport {
    public static final long MAX_CRAFT_AMOUNT = Long.MAX_VALUE;
    public static final int DEFAULT_MAX_CRAFT_AMOUNT = Integer.MAX_VALUE;
    public static final int LONG_CRAFT_TEXT_MAX_LENGTH = 19;
    public static final int DEFAULT_CRAFT_TEXT_MAX_LENGTH = 16;

    private LongCraftOrderSupport() {
    }

    public static void openCraftAmountMenu(ServerPlayer player, MenuHostLocator locator, AEKey whatToCraft, long amount) {
        long normalizedAmount = normalizeAmount(amount);
        int displayAmount = (int) Math.min(DEFAULT_MAX_CRAFT_AMOUNT, normalizedAmount);

        CraftAmountMenu.open(player, locator, whatToCraft, displayAmount);
        if (player.containerMenu instanceof CraftAmountMenu craftAmountMenu
                && craftAmountMenu instanceof LongCraftAmountMenuBridge bridge) {
            bridge.broadenedae$setRequestedAmount(whatToCraft, normalizedAmount,
                    FeatureToggles.isUnlimitedCraftOrdersEnabled());
            craftAmountMenu.broadcastChanges();
        }
    }

    public static long normalizeAmount(long amount) {
        return Math.max(1L, amount);
    }
}
