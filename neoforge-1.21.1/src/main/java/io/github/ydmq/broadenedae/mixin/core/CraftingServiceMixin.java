package io.github.ydmq.broadenedae.mixin.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEKey;
import appeng.me.service.CraftingService;
import appeng.me.service.helpers.NetworkCraftingProviders;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.primaryoutput.StableResolvedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternDetailsExpander;
import io.github.ydmq.broadenedae.core.primaryoutput.SlottedPatternDetails;
import io.github.ydmq.broadenedae.core.primaryoutput.WrappedPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalSlottedPatternDetails;

@Mixin(value = CraftingService.class, remap = false)
public abstract class CraftingServiceMixin {
    @Shadow
    @Final
    private NetworkCraftingProviders craftingProviders;

    @Inject(method = "getCraftingFor", at = @At("RETURN"), cancellable = true)
    private void broadenedae$prioritizeWrappedCraftingFor(AEKey whatToCraft,
            CallbackInfoReturnable<Collection<IPatternDetails>> cir) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled()) {
            return;
        }

        var patterns = cir.getReturnValue();
        if (patterns == null || patterns.isEmpty()) {
            return;
        }

        var deduped = new LinkedHashMap<IPatternDetails, IPatternDetails>();
        for (var pattern : patterns) {
            deduped.merge(broadenedae$getPatternEquivalenceKey(pattern), pattern,
                    CraftingServiceMixin::broadenedae$pickPreferredPattern);
        }

        var prioritized = new ArrayList<>(deduped.values());
        prioritized.sort((left, right) -> Integer.compare(
                broadenedae$getCraftingPriority(right),
                broadenedae$getCraftingPriority(left)));
        if (!prioritized.equals(List.copyOf(patterns))) {
            cir.setReturnValue(List.copyOf(prioritized));
        }
    }

    @Inject(method = "getProviders", at = @At("RETURN"), cancellable = true)
    private void broadenedae$normalizeProviderLookup(IPatternDetails key,
            CallbackInfoReturnable<Iterable<ICraftingProvider>> cir) {
        long requestedMultiplier = broadenedae$getRequestedMultiplier(key);
        if (!FeatureToggles.isAe2AllPrimaryEnabled()) {
            if (requestedMultiplier > 1L) {
                BroadenedAeMod.LOGGER.debug("WPAE getProviders requested={} multiplier={} ae2allprimaryDisabled providers={}",
                PatternDetailsExpander.describePattern(key),
                requestedMultiplier,
                broadenedae$describeProviders(cir.getReturnValue()));
            }
            return;
        }

        var providers = cir.getReturnValue();
        if (providers.iterator().hasNext()) {
            if (requestedMultiplier > 1L) {
                BroadenedAeMod.LOGGER.debug("WPAE getProviders requested={} multiplier={} providers={}",
                PatternDetailsExpander.describePattern(key),
                requestedMultiplier,
                broadenedae$describeProviders(providers));
            }
            return;
        }

        var normalizedKey = PatternDetailsExpander.normalizeProviderLookup(key);
        if (normalizedKey == null || normalizedKey.equals(key)) {
            return;
        }

        var normalizedProviders = this.craftingProviders.getMediums(normalizedKey);
        if (normalizedProviders.iterator().hasNext()) {
            BroadenedAeMod.LOGGER.debug(
                    "broadenedae provider lookup fallback requested={} normalized={}",
                    PatternDetailsExpander.describePattern(key),
                    PatternDetailsExpander.describePattern(normalizedKey));
            if (requestedMultiplier > 1L) {
                BroadenedAeMod.LOGGER.debug("WPAE getProviders fallback requested={} multiplier={} normalized={} providers={}",
                PatternDetailsExpander.describePattern(key),
                requestedMultiplier,
                PatternDetailsExpander.describePattern(normalizedKey),
                broadenedae$describeProviders(normalizedProviders));
            }
            cir.setReturnValue(normalizedProviders);
            return;
        }

        if (requestedMultiplier > 1L) {
            BroadenedAeMod.LOGGER.debug("WPAE getProviders empty requested={} multiplier={} normalized={}",
            PatternDetailsExpander.describePattern(key),
            requestedMultiplier,
            normalizedKey == null ? "null" : PatternDetailsExpander.describePattern(normalizedKey));
        }
    }

    private static int broadenedae$getCraftingPriority(IPatternDetails details) {
        int priority = 0;
        if (details instanceof UniversalSlottedPatternDetails) {
            priority += 300;
        } else if (details instanceof SlottedPatternDetails) {
            priority += 200;
        } else if (details instanceof WrappedPatternDetails) {
            priority += 100;
        }
        if (PatternDetailsExpander.unwrapToBaseProcessing(details) != null) {
            priority += 10;
        }
        if (UniversalPatternScalingSupport.isScaledProcessingPattern(details)) {
            priority += 200;
        }
        if (UniversalPatternScalingSupport.allowsScaling(details)) {
            priority += 400;
        }
        return priority;
    }

    private static IPatternDetails broadenedae$getPatternEquivalenceKey(IPatternDetails details) {
        var metadata = PatternDetailsExpander.captureWrapperMetadata(details);
        if (metadata != null) {
            return PatternDetailsExpander.rewrap(metadata.basePattern(), metadata);
        }

        var basePattern = PatternDetailsExpander.unwrapToBaseProcessing(details);
        return basePattern != null ? basePattern : PatternDetailsExpander.unwrap(details);
    }

    private static IPatternDetails broadenedae$pickPreferredPattern(IPatternDetails left, IPatternDetails right) {
        return broadenedae$getCraftingPriority(right) > broadenedae$getCraftingPriority(left) ? right : left;
    }

    private static long broadenedae$getRequestedMultiplier(IPatternDetails details) {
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

    private static List<String> broadenedae$describeProviders(Iterable<ICraftingProvider> providers) {
        var descriptions = new ArrayList<String>();
        if (providers == null) {
            return descriptions;
        }

        for (var provider : providers) {
            if (provider == null) {
                continue;
            }
            descriptions.add(provider.getClass().getName());
            if (descriptions.size() >= 8) {
                break;
            }
        }
        return descriptions;
    }
}
