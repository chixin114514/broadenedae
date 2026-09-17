package io.github.ydmq.broadenedae.core.crafting;

import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.stacks.AEKey;

public interface LongCraftConfirmMenuBridge {
    boolean broadenedae$planJobLong(AEKey whatToCraft, long amount, CalculationStrategy strategy);
}
