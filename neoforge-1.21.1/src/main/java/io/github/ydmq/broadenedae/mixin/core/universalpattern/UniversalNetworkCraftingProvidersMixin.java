package io.github.ydmq.broadenedae.mixin.core.universalpattern;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.me.service.helpers.NetworkCraftingProviders;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.primaryoutput.SlottedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.WrappedPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalSlottedPatternDetails;

@Mixin(value = NetworkCraftingProviders.class, priority = 500, remap = false)
public abstract class UniversalNetworkCraftingProvidersMixin {
    @Shadow
    @Final
    private Map<IPatternDetails, ?> craftingMethods;

    @Shadow
    @Final
    private Map<AEKey, ?> craftableItems;

    @Inject(method = "addProvider", at = @At("RETURN"), remap = false)
    private void broadenedae$universalpattern$logRegisteredWildcardPatterns(IGridNode node,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!BroadenedAeMod.LOGGER.isDebugEnabled()) {
            return;
        }

        var registered = new ArrayList<IPatternDetails>();
        for (var key : this.craftingMethods.keySet()) {
            if (broadenedae$universalpattern$getWildcardSlot(key) != null) {
                registered.add(key);
            }
        }

        if (registered.isEmpty()) {
            return;
        }

        var outputs = new LinkedHashSet<String>();
        for (var details : registered) {
            if (outputs.size() >= 20) {
                break;
            }
            var primaryOutput = details.getPrimaryOutput();
            outputs.add(primaryOutput == null ? "null" : primaryOutput.toString());
        }

        BroadenedAeMod.LOGGER.debug(
                "WPAE addProvider wildcardRegistered={} craftableKeys={} outputSamples={}",
                registered.size(),
                this.craftableItems.size(),
                outputs);
    }

    @Inject(method = "getCraftingFor", at = @At("RETURN"), cancellable = true, remap = false)
    private void broadenedae$universalpattern$prioritizeWildcardCraftingFor(AEKey whatToCraft,
            CallbackInfoReturnable<Collection<IPatternDetails>> cir) {
        var patterns = cir.getReturnValue();
        if (patterns == null || patterns.isEmpty()) {
            return;
        }

        var prioritized = new ArrayList<>(patterns);
        prioritized.sort((left, right) -> Integer.compare(
                broadenedae$universalpattern$getCraftingPriority(right),
                broadenedae$universalpattern$getCraftingPriority(left)));
        if (!prioritized.equals(List.copyOf(patterns))) {
            cir.setReturnValue(List.copyOf(prioritized));
            patterns = cir.getReturnValue();
        }

        var wildcardPatterns = new ArrayList<IPatternDetails>();
        for (var pattern : patterns) {
            if (broadenedae$universalpattern$getWildcardSlot(pattern) != null) {
                wildcardPatterns.add(pattern);
            }
        }

        if (wildcardPatterns.isEmpty()) {
            return;
        }

        if (!BroadenedAeMod.LOGGER.isDebugEnabled()) {
            return;
        }

        BroadenedAeMod.LOGGER.debug(
                "WPAE getCraftingFor key={} total={} wildcard={} variants={}",
                whatToCraft,
                patterns.size(),
                wildcardPatterns.size(),
                broadenedae$universalpattern$describeWildcardPatterns(wildcardPatterns, 20));
    }

    @Inject(method = "getMediums", at = @At("RETURN"), cancellable = true, remap = false)
    private void broadenedae$universalpattern$findEquivalentMediums(IPatternDetails key,
            CallbackInfoReturnable<Iterable<ICraftingProvider>> cir) {
        var directProviders = cir.getReturnValue();
        if (directProviders != null && directProviders.iterator().hasNext()) {
            return;
        }

        var matchingPatterns = new ArrayList<IPatternDetails>();
        for (var candidate : this.craftingMethods.keySet()) {
            if (broadenedae$universalpattern$matchesPatternKey(candidate, key)) {
                matchingPatterns.add(candidate);
            }
        }
        matchingPatterns.sort((left, right) -> Integer.compare(
                broadenedae$universalpattern$getCraftingPriority(right),
                broadenedae$universalpattern$getCraftingPriority(left)));

        var matchedProviders = new LinkedHashSet<ICraftingProvider>();
        for (var candidate : matchingPatterns) {
            Object providers = this.craftingMethods.get(candidate);
            if (!(providers instanceof Iterable<?> iterableProviders)) {
                continue;
            }

            for (Object provider : iterableProviders) {
                if (provider instanceof ICraftingProvider craftingProvider) {
                    matchedProviders.add(craftingProvider);
                }
            }
        }

        if (!matchedProviders.isEmpty()) {
            cir.setReturnValue(List.copyOf(matchedProviders));
        }
    }

    @Unique
    private static boolean broadenedae$universalpattern$matchesPatternKey(IPatternDetails left, IPatternDetails right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }

        Integer leftSlot = broadenedae$universalpattern$getWildcardSlot(left);
        Integer rightSlot = broadenedae$universalpattern$getWildcardSlot(right);
        if (leftSlot != null || rightSlot != null) {
            if (leftSlot == null || rightSlot == null || leftSlot.intValue() != rightSlot.intValue()) {
                return false;
            }
        }

        String leftVariantKey = broadenedae$universalpattern$getVariantKey(left);
        String rightVariantKey = broadenedae$universalpattern$getVariantKey(right);
        if (leftVariantKey != null || rightVariantKey != null) {
            if (leftVariantKey == null || rightVariantKey == null || !leftVariantKey.equals(rightVariantKey)) {
                return false;
            }
        }

        var canonicalLeft = broadenedae$universalpattern$canonicalPatternForLookup(left);
        var canonicalRight = broadenedae$universalpattern$canonicalPatternForLookup(right);
        return canonicalLeft == canonicalRight || canonicalLeft.equals(canonicalRight)
                || canonicalRight.equals(canonicalLeft);
    }

    @Unique
    private static int broadenedae$universalpattern$getCraftingPriority(IPatternDetails details) {
        int priority = 0;
        if (broadenedae$universalpattern$getWildcardSlot(details) != null) {
            priority += 100;
        }
        if (broadenedae$universalpattern$isAe2AllPrimaryWrapper(details)) {
            priority += 100;
        }
        if (details instanceof appeng.crafting.pattern.AEProcessingPattern) {
            priority += 10;
        }
        if (UniversalPatternScalingSupport.isScaledProcessingPattern(details)) {
            priority += 1;
        }
        if (UniversalPatternScalingSupport.allowsScaling(details)) {
            priority += 1;
        }
        return priority;
    }

    @Unique
    private static IPatternDetails broadenedae$universalpattern$canonicalPatternForLookup(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }

            var unwrapped = broadenedae$universalpattern$unwrapAe2AllPrimaryWrapper(current);
            if (unwrapped != current) {
                current = unwrapped;
                continue;
            }
            return current;
        }
        return details;
    }

    @Unique
    private static Integer broadenedae$universalpattern$getWildcardSlot(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern.slotIndex();
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }

            var unwrapped = broadenedae$universalpattern$unwrapAe2AllPrimaryWrapper(current);
            if (unwrapped != current) {
                current = unwrapped;
                continue;
            }
            break;
        }
        return null;
    }

    @Unique
    private static String broadenedae$universalpattern$getVariantKey(IPatternDetails details) {
        IPatternDetails current = details;
        while (current != null) {
            if (current instanceof UniversalSlottedPatternDetails slottedPattern) {
                return slottedPattern.variantKey();
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }

            var unwrapped = broadenedae$universalpattern$unwrapAe2AllPrimaryWrapper(current);
            if (unwrapped != current) {
                current = unwrapped;
                continue;
            }
            break;
        }
        return null;
    }

    @Unique
    private static List<String> broadenedae$universalpattern$describeWildcardPatterns(List<IPatternDetails> patterns, int limit) {
        var descriptions = new ArrayList<String>();
        for (var pattern : patterns) {
            if (descriptions.size() >= limit) {
                break;
            }
            descriptions.add(broadenedae$universalpattern$describeWildcardPattern(pattern));
        }
        return descriptions;
    }

    @Unique
    private static String broadenedae$universalpattern$describeWildcardPattern(IPatternDetails pattern) {
        var primaryOutput = pattern.getPrimaryOutput();
        return "slot=" + broadenedae$universalpattern$getWildcardSlot(pattern)
                + ",variant=" + broadenedae$universalpattern$getVariantKey(pattern)
                + ",allowScaling=" + UniversalPatternScalingSupport.allowsScaling(pattern)
                + ",limit=" + UniversalPatternScalingSupport.getScalingLimit(pattern)
                + ",output=" + (primaryOutput == null ? "null" : primaryOutput)
                + ",cls=" + pattern.getClass().getSimpleName();
    }

    @Unique
    private static IPatternDetails broadenedae$universalpattern$unwrapAe2AllPrimaryWrapper(IPatternDetails details) {
        if (details instanceof WrappedPatternDetails w) {
            return w.delegate();
        }
        if (details instanceof SlottedPatternDetails s) {
            return s.delegate();
        }
        return details;
    }

    @Unique
    private static boolean broadenedae$universalpattern$isAe2AllPrimaryWrapper(IPatternDetails details) {
        return details instanceof WrappedPatternDetails || details instanceof SlottedPatternDetails;
    }
}
