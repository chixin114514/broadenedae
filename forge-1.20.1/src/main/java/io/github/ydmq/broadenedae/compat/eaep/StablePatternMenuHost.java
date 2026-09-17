package io.github.ydmq.broadenedae.compat.eaep;

import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.gtceu.StablePatternContext;

public interface StablePatternMenuHost {
    StablePatternContext broadenedae$getPendingStableContext();

    void broadenedae$setPendingStableContext(StablePatternContext context);

    void broadenedae$clearPendingStableContext();

    void broadenedae$setAndSyncPendingStableContext(StablePatternContext context);

    void broadenedae$clearAndSyncPendingStableContext();

    ItemStack broadenedae$getEncodedPatternStack();

    void broadenedae$setEncodedPatternStack(ItemStack stack);

    boolean broadenedae$applyPendingStableMetadataToEncodedPattern(String reason);
}
