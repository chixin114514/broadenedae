package io.github.ydmq.broadenedae.core.crafting;

import appeng.api.stacks.AEKey;

public interface LongCraftAmountMenuBridge {
    void broadenedae$setRequestedAmount(AEKey whatToCraft, long amount, boolean enabled);

    long broadenedae$getRequestedAmount();

    boolean broadenedae$isLongCraftOrderEnabled();

    void broadenedae$confirmLong(long amount, boolean craftMissingAmount, boolean autoStart);
}
