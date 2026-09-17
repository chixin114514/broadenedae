package io.github.ydmq.broadenedae.mixin.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.GenericStack;
import appeng.crafting.CraftingCalculation;
import appeng.crafting.CraftingPlan;
import appeng.crafting.inv.CraftingSimulationState;
import appeng.crafting.pattern.AEProcessingPattern;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.primaryoutput.PatternDetailsExpander;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;

@Mixin(value = CraftingSimulationState.class, priority = 500, remap = false)
public abstract class CraftingSimulationStateMixin {
    @Inject(method = "buildCraftingPlan", at = @At("HEAD"))
    private static void broadenedae$buildWrappedCraftingPlan(CraftingSimulationState simulationState,
            CraftingCalculation calculation, long amount, CallbackInfoReturnable<CraftingPlan> cir) {
        var crafts = ((CraftingSimulationStateAccessor) simulationState).broadenedae$getCrafts();
        if (crafts.isEmpty()) {
            return;
        }

        BroadenedAeMod.LOGGER.debug("WPAE buildCraftingPlan crafts={} output={}.", crafts.size(),
                calculation.getOutput());

        var normalization = broadenedae$normalizeWrappedPatterns(crafts);
        BroadenedAeMod.LOGGER.debug("WPAE buildCraftingPlan normalization changed={} normalized={}.",
                normalization.changed(), broadenedae$describePatternMap(normalization.normalizedPatterns()));
        if (!normalization.changed()) {
            return;
        }

        var scaledPatterns = broadenedae$applyRequestedScaling(normalization.normalizedPatterns(),
                normalization.wrapperRequests());
        BroadenedAeMod.LOGGER.debug("WPAE buildCraftingPlan scaled={}.",
                broadenedae$describePatternMap(scaledPatterns));
        var replay = broadenedae$rewrapPatterns(scaledPatterns, normalization.wrapperRequests());
        BroadenedAeMod.LOGGER.debug("WPAE buildCraftingPlan replayed={}.",
                broadenedae$describePatternMap(replay.rebuiltPatterns()));
        if (broadenedae$hasRemainingRequests(replay.remainingRequests())) {
            BroadenedAeMod.LOGGER.warn(
                    "Failed to replay wrapped patterns, falling back to vanilla plan. normalized={} remaining={}",
                    broadenedae$describePatternMap(scaledPatterns),
                    broadenedae$describeWrapperRequests(replay.remainingRequests()));
            return;
        }

        crafts.clear();
        crafts.putAll(replay.rebuiltPatterns());
    }

    private static NormalizationResult broadenedae$normalizeWrappedPatterns(Map<IPatternDetails, Long> crafts) {
        var normalizedPatterns = new LinkedHashMap<IPatternDetails, Long>(crafts.size());
        var wrapperRequests = new LinkedHashMap<AEProcessingPattern, List<WrapperRequest>>();
        boolean changed = false;
        for (var entry : crafts.entrySet()) {
            var metadata = PatternDetailsExpander.captureWrapperMetadata(entry.getKey());
            if (metadata == null) {
                normalizedPatterns.merge(entry.getKey(), entry.getValue(), Long::sum);
                continue;
            }

            changed = true;
            normalizedPatterns.merge(metadata.basePattern(), entry.getValue(), Long::sum);
            wrapperRequests.computeIfAbsent(metadata.basePattern(), ignored -> new ArrayList<>())
                    .add(new WrapperRequest(entry.getKey(), metadata, entry.getValue()));
        }
        return new NormalizationResult(changed, Map.copyOf(normalizedPatterns), broadenedae$freezeWrapperRequests(wrapperRequests));
    }

    private static RewrapResult broadenedae$rewrapPatterns(Map<IPatternDetails, Long> plannedPatterns,
            Map<AEProcessingPattern, List<WrapperRequest>> wrapperRequests) {
        var remainingRequests = broadenedae$copyWrapperRequests(wrapperRequests);
        var rebuiltPatterns = new LinkedHashMap<IPatternDetails, Long>(plannedPatterns.size());
        for (var entry : plannedPatterns.entrySet()) {
            var basePattern = PatternDetailsExpander.unwrapToBaseProcessing(entry.getKey());
            var requests = basePattern == null ? null : remainingRequests.get(basePattern);
            if (requests == null || requests.isEmpty()) {
                rebuiltPatterns.merge(entry.getKey(), entry.getValue(), Long::sum);
                continue;
            }

            var replay = broadenedae$replayWrappedPattern(entry.getKey(), entry.getValue(), requests);
            replay.rebuiltPatterns().forEach((pattern, times) -> rebuiltPatterns.merge(pattern, times, Long::sum));
            if (replay.remainingRequests().isEmpty()) {
                remainingRequests.remove(basePattern);
            } else {
                remainingRequests.put(basePattern, replay.remainingRequests());
            }
        }
        return new RewrapResult(Map.copyOf(rebuiltPatterns), broadenedae$freezeWrapperRequests(remainingRequests));
    }

    private static Map<IPatternDetails, Long> broadenedae$applyRequestedScaling(Map<IPatternDetails, Long> plannedPatterns,
            Map<AEProcessingPattern, List<WrapperRequest>> wrapperRequests) {
        var scaledPatterns = new LinkedHashMap<IPatternDetails, Long>(plannedPatterns.size());
        boolean changed = false;
        for (var entry : plannedPatterns.entrySet()) {
            var details = entry.getKey();
            long craftTimes = entry.getValue();
            if (!(details instanceof AEProcessingPattern processingPattern)
                    || UniversalPatternScalingSupport.isScaledProcessingPattern(details)
                    || craftTimes <= 1L) {
                scaledPatterns.merge(details, craftTimes, Long::sum);
                continue;
            }

            IPatternDetails scalingDetails = details;
            var requests = wrapperRequests.get(processingPattern);
            if (requests != null && !requests.isEmpty()
                    && !UniversalPatternScalingSupport.allowsScaling(scalingDetails)) {
                scalingDetails = requests.get(0).requestedPattern();
            }
            if (!UniversalPatternScalingSupport.allowsScaling(scalingDetails)) {
                scaledPatterns.merge(details, craftTimes, Long::sum);
                continue;
            }

            int multiplierLimit = UniversalPatternScalingSupport.getScalingLimit(scalingDetails);
            if (multiplierLimit > 1) {
                changed |= broadenedae$splitScaledPattern(scaledPatterns, details, scalingDetails, processingPattern,
                        craftTimes, multiplierLimit);
                continue;
            }

            var scaledPattern = UniversalPatternScalingSupport.createScaledProcessingPattern(processingPattern, craftTimes);
            if (scaledPattern == processingPattern) {
                scaledPatterns.merge(details, craftTimes, Long::sum);
                continue;
            }

            changed = true;
            PatternDetailsExpander.copyScalingState(scalingDetails, scaledPattern);
            scaledPatterns.merge(scaledPattern, 1L, Long::sum);
        }
        return changed ? Map.copyOf(scaledPatterns) : plannedPatterns;
    }

    private static boolean broadenedae$splitScaledPattern(Map<IPatternDetails, Long> rebuiltPatterns,
            IPatternDetails originalDetails, IPatternDetails scalingDetails, AEProcessingPattern processingPattern,
            long craftTimes, int multiplierLimit) {
        long scaledExecutions = craftTimes / multiplierLimit;
        long remainder = craftTimes % multiplierLimit;
        boolean changed = false;

        if (scaledExecutions > 0L) {
            var scaledPattern = UniversalPatternScalingSupport.createScaledProcessingPattern(processingPattern,
                    multiplierLimit);
            if (scaledPattern == processingPattern) {
                rebuiltPatterns.merge(originalDetails, craftTimes, Long::sum);
                return false;
            }
            PatternDetailsExpander.copyScalingState(scalingDetails, scaledPattern);
            rebuiltPatterns.merge(scaledPattern, scaledExecutions, Long::sum);
            changed = true;
        }

        if (remainder > 1L) {
            var scaledRemainder = UniversalPatternScalingSupport.createScaledProcessingPattern(processingPattern,
                    remainder);
            if (scaledRemainder == processingPattern) {
                rebuiltPatterns.merge(originalDetails, craftTimes, Long::sum);
                return false;
            }
            PatternDetailsExpander.copyScalingState(scalingDetails, scaledRemainder);
            rebuiltPatterns.merge(scaledRemainder, 1L, Long::sum);
            changed = true;
        } else if (remainder == 1L) {
            rebuiltPatterns.merge(originalDetails, 1L, Long::sum);
        }

        return changed;
    }

    private static ReplayResult broadenedae$replayWrappedPattern(IPatternDetails plannedPattern, long plannedTimes,
            List<WrapperRequest> requests) {
        var basePattern = PatternDetailsExpander.unwrapToBaseProcessing(plannedPattern);
        if (basePattern == null) {
            return new ReplayResult(Map.of(plannedPattern, plannedTimes), List.copyOf(requests));
        }

        var rebuiltPatterns = new LinkedHashMap<IPatternDetails, Long>();
        var remainingRequests = new ArrayList<>(requests);
        long remainingExecutions = plannedTimes;
        long craftsPerExecution = broadenedae$getCraftsPerExecution(plannedPattern);
        while (remainingExecutions > 0L) {
            if (remainingRequests.isEmpty()) {
                rebuiltPatterns.merge(basePattern, remainingExecutions, Long::sum);
                break;
            }

            var request = remainingRequests.get(0);
            if (request.craftTimes() < craftsPerExecution) {
                break;
            }
            var rebuiltPattern = PatternDetailsExpander.rewrap(basePattern, request.metadata());
            rebuiltPattern = broadenedae$restoreWrappedScaling(plannedPattern, request.requestedPattern(), rebuiltPattern);
            rebuiltPatterns.merge(rebuiltPattern, 1L, Long::sum);

            remainingExecutions--;
            if (request.craftTimes() == craftsPerExecution) {
                remainingRequests.remove(0);
            } else {
                remainingRequests.set(0,
                        new WrapperRequest(request.requestedPattern(), request.metadata(),
                                request.craftTimes() - craftsPerExecution));
            }
        }

        return new ReplayResult(Map.copyOf(rebuiltPatterns), List.copyOf(remainingRequests));
    }

    private static long broadenedae$getCraftsPerExecution(IPatternDetails plannedPattern) {
        if (UniversalPatternScalingSupport.isScaledProcessingPattern(plannedPattern)) {
            return Math.max(1L, UniversalPatternScalingSupport.getRequestedMultiplier(plannedPattern));
        }
        return 1L;
    }

    private static IPatternDetails broadenedae$restoreWrappedScaling(IPatternDetails plannedPattern,
            IPatternDetails requestedPattern, IPatternDetails rebuiltPattern) {
        var scalingSource = UniversalPatternScalingSupport.isScaledProcessingPattern(plannedPattern)
                ? plannedPattern
                : requestedPattern;
        var restoredPattern = PatternDetailsExpander.restoreRequestedScaling(scalingSource, rebuiltPattern);
        PatternDetailsExpander.copyScalingState(requestedPattern, restoredPattern);
        return restoredPattern;
    }

    private static boolean broadenedae$hasRemainingRequests(
            Map<AEProcessingPattern, List<WrapperRequest>> remainingRequests) {
        return remainingRequests.values().stream().anyMatch(requests -> !requests.isEmpty());
    }

    private static Map<AEProcessingPattern, List<WrapperRequest>> broadenedae$freezeWrapperRequests(
            Map<AEProcessingPattern, List<WrapperRequest>> wrapperRequests) {
        var frozen = new LinkedHashMap<AEProcessingPattern, List<WrapperRequest>>(wrapperRequests.size());
        for (var entry : wrapperRequests.entrySet()) {
            frozen.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return frozen;
    }

    private static Map<AEProcessingPattern, List<WrapperRequest>> broadenedae$copyWrapperRequests(
            Map<AEProcessingPattern, List<WrapperRequest>> wrapperRequests) {
        var copied = new LinkedHashMap<AEProcessingPattern, List<WrapperRequest>>(wrapperRequests.size());
        for (var entry : wrapperRequests.entrySet()) {
            copied.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return copied;
    }

    private static String broadenedae$describePatternMap(Map<IPatternDetails, Long> patterns) {
        return patterns.entrySet().stream()
                .map(entry -> PatternDetailsExpander.describePattern(entry.getKey()) + "x" + entry.getValue())
                .collect(Collectors.joining(", "));
    }

    private static String broadenedae$describeWrapperRequests(
            Map<AEProcessingPattern, List<WrapperRequest>> wrapperRequests) {
        return wrapperRequests.entrySet().stream()
                .map(entry -> PatternDetailsExpander.describePattern(entry.getKey()) + " -> " + entry.getValue().stream()
                        .map(request -> request.metadata().kind().name().toLowerCase()
                                + "(primary=" + request.metadata().primaryOutputIndex()
                                + ((request.metadata().kind() == PatternDetailsExpander.WrapperKind.SLOTTED
                                        || request.metadata().kind() == PatternDetailsExpander.WrapperKind.UNIVERSAL_SLOTTED)
                                                ? ",slot=" + request.metadata().slotIndex()
                                                : "")
                                + (request.metadata().kind() == PatternDetailsExpander.WrapperKind.UNIVERSAL_SLOTTED
                                        ? ",variant=" + request.metadata().layers().get(0).variantKey()
                                        : "")
                                + ",times=" + request.craftTimes() + ")")
                        .collect(Collectors.joining("|")))
                .collect(Collectors.joining(", "));
    }

    private record WrapperRequest(IPatternDetails requestedPattern, PatternDetailsExpander.WrapperMetadata metadata,
            long craftTimes) {
    }

    private record NormalizationResult(boolean changed, Map<IPatternDetails, Long> normalizedPatterns,
            Map<AEProcessingPattern, List<WrapperRequest>> wrapperRequests) {
    }

    private record RewrapResult(Map<IPatternDetails, Long> rebuiltPatterns,
            Map<AEProcessingPattern, List<WrapperRequest>> remainingRequests) {
    }

    private record ReplayResult(Map<IPatternDetails, Long> rebuiltPatterns, List<WrapperRequest> remainingRequests) {
    }
}
