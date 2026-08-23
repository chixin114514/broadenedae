package io.github.ydmq.broadenedae.compat.gtl;

import java.util.concurrent.atomic.AtomicLong;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.KeyCounter;
import io.github.ydmq.broadenedae.compat.gtl.StableResolvedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.SlottedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.WrappedPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalSlottedPatternDetails;

public final class GtlCraftingTelemetry {
    private static final AtomicLong MAX_SCALED_INPUT_AMOUNT = new AtomicLong();
    private static final AtomicLong MAX_REQUESTED_MULTIPLIER = new AtomicLong();

    private GtlCraftingTelemetry() {
    }

    public static void reset() {
        MAX_SCALED_INPUT_AMOUNT.set(0L);
        MAX_REQUESTED_MULTIPLIER.set(0L);
    }

    public static void recordPush(IPatternDetails details, KeyCounter[] inputHolder) {
        updateMax(MAX_SCALED_INPUT_AMOUNT, getMaxInputAmount(inputHolder));
        updateMax(MAX_REQUESTED_MULTIPLIER, getRequestedMultiplier(details));
    }

    public static long getMaxScaledInputAmount() {
        return MAX_SCALED_INPUT_AMOUNT.get();
    }

    public static long getMaxRequestedMultiplier() {
        return MAX_REQUESTED_MULTIPLIER.get();
    }

    private static void updateMax(AtomicLong target, long candidate) {
        long current = target.get();
        while (candidate > current && !target.compareAndSet(current, candidate)) {
            current = target.get();
        }
    }

    private static long getMaxInputAmount(KeyCounter[] inputHolder) {
        if (inputHolder == null) {
            return 0L;
        }

        long maxAmount = 0L;
        for (var counter : inputHolder) {
            if (counter == null || counter.isEmpty()) {
                continue;
            }
            for (var entry : counter) {
                maxAmount = Math.max(maxAmount, entry.getLongValue());
            }
        }
        return maxAmount;
    }

    private static long getRequestedMultiplier(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                return UniversalPatternScalingSupport.getRequestedMultiplier(current);
            }
            if (current instanceof StableResolvedPatternDetails stableResolvedPattern) {
                current = stableResolvedPattern.delegate();
                continue;
            }
            if (current instanceof UniversalSlottedPatternDetails universalSlottedPattern) {
                current = universalSlottedPattern.delegate();
                continue;
            }
            if (current instanceof SlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (current instanceof WrappedPatternDetails wrappedPattern) {
                current = wrappedPattern.delegate();
                continue;
            }
            break;
        }
        return 1L;
    }
}
