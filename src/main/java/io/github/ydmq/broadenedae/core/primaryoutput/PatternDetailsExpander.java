package io.github.ydmq.broadenedae.core.primaryoutput;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import appeng.api.crafting.IPatternDetails;
import appeng.crafting.pattern.AEProcessingPattern;
import io.github.ydmq.broadenedae.compat.gtl.StableResolvedPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternDetails;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternScalingSupport;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalSlottedPatternDetails;

public final class PatternDetailsExpander {
    private PatternDetailsExpander() {
    }

    public static List<IPatternDetails> expand(List<IPatternDetails> patterns) {
        if (patterns.isEmpty()) {
            return patterns;
        }

        List<IPatternDetails> expanded = null;
        for (int patternIndex = 0; patternIndex < patterns.size(); patternIndex++) {
            var pattern = patterns.get(patternIndex);
            int[] primaryOutputs = PatternPrimaryOutputs.getPrimaryOutputIndices(pattern);
            if (primaryOutputs.length <= 1 && (primaryOutputs.length == 0 || primaryOutputs[0] == 0)) {
                if (expanded != null) {
                    expanded.add(pattern);
                }
                continue;
            }

            if (expanded == null) {
                expanded = new ArrayList<>(patterns.size() + primaryOutputs.length);
                expanded.addAll(patterns.subList(0, patternIndex));
            }

            for (int primaryOutputIndex : primaryOutputs) {
                expanded.add(primaryOutputIndex == 0 ? pattern : new WrappedPatternDetails(pattern, primaryOutputIndex));
            }
        }

        return expanded == null ? patterns : List.copyOf(expanded);
    }

    public static IPatternDetails unwrap(IPatternDetails details) {
        IPatternDetails current = details;
        while (true) {
            if (current instanceof StableResolvedPatternDetails stableResolvedPattern) {
                current = stableResolvedPattern.delegate();
                continue;
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof UniversalPatternDetails universalPattern) {
                current = universalPattern.delegate();
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                current = wrapped.delegate();
                continue;
            }
            if (current instanceof SlottedPatternDetails slotted) {
                current = slotted.delegate();
                continue;
            }
            if (current instanceof UniversalSlottedPatternDetails universalSlottedPattern) {
                current = universalSlottedPattern.delegate();
                continue;
            }
            return current;
        }
    }

    public static AEProcessingPattern unwrapToBaseProcessing(IPatternDetails details) {
        var current = unwrap(details);
        return current instanceof AEProcessingPattern processing ? processing : null;
    }

    public static WrapperMetadata captureWrapperMetadata(IPatternDetails details) {
        if (details == null) {
            return null;
        }

        var wrappers = new ArrayList<WrapperLayer>(2);
        String variantKey = null;
        IPatternDetails current = details;
        while (true) {
            if (current instanceof StableResolvedPatternDetails stableResolvedPattern) {
                current = stableResolvedPattern.delegate();
                continue;
            }
            if (UniversalPatternScalingSupport.isScaledProcessingPattern(current)) {
                current = UniversalPatternScalingSupport.unwrapScaledProcessingPattern(current);
                continue;
            }
            if (current instanceof UniversalPatternDetails universalPattern) {
                current = universalPattern.delegate();
                continue;
            }
            if (current instanceof WrappedPatternDetails wrapped) {
                wrappers.add(new WrapperLayer(WrapperKind.WRAPPED, -1, wrapped.primaryOutputIndex(), null, false));
                current = wrapped.delegate();
                continue;
            }
            if (current instanceof SlottedPatternDetails slotted) {
                wrappers.add(new WrapperLayer(WrapperKind.SLOTTED, slotted.slotIndex(), slotted.primaryOutputIndex(),
                        null, false));
                current = slotted.delegate();
                continue;
            }
            if (current instanceof UniversalSlottedPatternDetails universalSlottedPattern) {
                variantKey = universalSlottedPattern.variantKey();
                wrappers.add(new WrapperLayer(WrapperKind.UNIVERSAL_SLOTTED, universalSlottedPattern.slotIndex(), 0,
                        universalSlottedPattern.variantKey(),
                        universalSlottedPattern.hideIntegratedCircuitsFromInputs()));
                current = universalSlottedPattern.delegate();
                continue;
            }
            break;
        }

        if (wrappers.isEmpty() || !(current instanceof AEProcessingPattern processing)) {
            return null;
        }

        return new WrapperMetadata(List.copyOf(wrappers), processing);
    }

    public static IPatternDetails rewrap(IPatternDetails details, WrapperMetadata metadata) {
        if (details == null || metadata == null) {
            return details;
        }

        IPatternDetails current = details;
        var layers = metadata.layers();
        for (int index = layers.size() - 1; index >= 0; index--) {
            var layer = layers.get(index);
            current = switch (layer.kind()) {
                case WRAPPED -> layer.primaryOutputIndex() == 0 ? current
                        : new WrappedPatternDetails(current, layer.primaryOutputIndex());
                case SLOTTED -> new SlottedPatternDetails(current, layer.slotIndex(), layer.primaryOutputIndex());
                case UNIVERSAL_SLOTTED -> UniversalSlottedPatternDetails.of(current, layer.slotIndex(),
                        layer.variantKey(), layer.hideIntegratedCircuitsFromInputs());
            };
        }
        return current;
    }

    public static IPatternDetails normalizeProviderLookup(IPatternDetails details) {
        if (details == null) {
            return null;
        }

        var metadata = captureWrapperMetadata(details);
        if (metadata != null) {
            return rewrap(metadata.basePattern(), metadata);
        }

        if (details instanceof StableResolvedPatternDetails stableResolvedPattern) {
            return normalizeProviderLookup(stableResolvedPattern.delegate());
        }

        if (details instanceof WrappedPatternDetails || details instanceof SlottedPatternDetails) {
            return details;
        }

        return unwrap(details);
    }

    public static IPatternDetails restoreRequestedScaling(IPatternDetails requestedDetails, IPatternDetails normalizedPattern) {
        long multiplier = getRequestedMultiplier(requestedDetails);
        if (multiplier <= 1L) {
            return normalizedPattern;
        }

        if (normalizedPattern instanceof StableResolvedPatternDetails stableResolvedPattern) {
            var restoredDelegate = restoreRequestedScaling(requestedDetails, stableResolvedPattern.delegate());
            if (restoredDelegate == stableResolvedPattern.delegate()) {
                return normalizedPattern;
            }
            return new StableResolvedPatternDetails(restoredDelegate, stableResolvedPattern.slotIndex(),
                    stableResolvedPattern.getOutputs());
        }

        if (normalizedPattern instanceof SlottedPatternDetails slottedPattern) {
            var restoredDelegate = restoreRequestedScaling(requestedDetails, slottedPattern.delegate());
            if (restoredDelegate == slottedPattern.delegate()) {
                return normalizedPattern;
            }
            var restored = new SlottedPatternDetails(restoredDelegate, slottedPattern.slotIndex(),
                    slottedPattern.primaryOutputIndex());
            copyScalingState(requestedDetails, restored);
            return restored;
        }

        if (normalizedPattern instanceof WrappedPatternDetails wrappedPattern) {
            var restoredDelegate = restoreRequestedScaling(requestedDetails, wrappedPattern.delegate());
            if (restoredDelegate == wrappedPattern.delegate()) {
                return normalizedPattern;
            }
            var restored = new WrappedPatternDetails(restoredDelegate, wrappedPattern.primaryOutputIndex());
            copyScalingState(requestedDetails, restored);
            return restored;
        }

        if (normalizedPattern instanceof UniversalSlottedPatternDetails universalSlottedPattern) {
            var restoredDelegate = restoreRequestedScaling(requestedDetails, universalSlottedPattern.delegate());
            if (restoredDelegate == universalSlottedPattern.delegate()) {
                return normalizedPattern;
            }
            var restored = UniversalSlottedPatternDetails.of(restoredDelegate, universalSlottedPattern.slotIndex(),
                    universalSlottedPattern.variantKey(), universalSlottedPattern.hideIntegratedCircuitsFromInputs());
            copyScalingState(requestedDetails, restored);
            return restored;
        }

        if (!(normalizedPattern instanceof AEProcessingPattern normalizedProcessing)
                || UniversalPatternScalingSupport.isScaledProcessingPattern(normalizedPattern)) {
            return normalizedPattern;
        }

        var restored = UniversalPatternScalingSupport.createScaledProcessingPattern(normalizedProcessing, multiplier);
        copyScalingState(requestedDetails, restored);
        return restored;
    }

    public static void copyScalingState(IPatternDetails source, IPatternDetails target) {
        if (!UniversalPatternScalingSupport.allowsScaling(source)
                && UniversalPatternScalingSupport.getScalingLimit(source) <= 0) {
            return;
        }

        UniversalPatternScalingSupport.setScalingState(target,
                UniversalPatternScalingSupport.allowsScaling(source),
                UniversalPatternScalingSupport.getScalingLimit(source));
    }

    public static String describePattern(IPatternDetails details) {
        if (details == null) {
            return "null";
        }
        var metadata = captureWrapperMetadata(details);
        if (metadata == null) {
            return details.getClass().getSimpleName();
        }

        var builder = new StringBuilder(details.getClass().getSimpleName()).append("[wrappers=");
        for (int index = 0; index < metadata.layers().size(); index++) {
            if (index > 0) {
                builder.append("->");
            }
            var layer = metadata.layers().get(index);
            builder.append(layer.kind().name().toLowerCase())
                    .append("(primary=")
                    .append(layer.primaryOutputIndex());
            if (layer.kind() == WrapperKind.SLOTTED || layer.kind() == WrapperKind.UNIVERSAL_SLOTTED) {
                builder.append(",slot=").append(layer.slotIndex());
            }
            if (layer.kind() == WrapperKind.UNIVERSAL_SLOTTED) {
                builder.append(",variant=").append(layer.variantKey());
            }
            builder.append(')');
        }
        return builder.append(']').toString();
    }

    public static List<IPatternDetails> expandSlotted(IPatternDetails pattern, int slotIndex) {
        return expandSlotted(pattern, slotIndex, PatternPrimaryOutputs.getPrimaryOutputIndices(pattern));
    }

    public static List<IPatternDetails> expandSlotted(IPatternDetails pattern, int slotIndex, int[] primaryOutputs) {
        if (primaryOutputs.length == 0) {
            return List.of();
        }

        var expanded = new ArrayList<IPatternDetails>(primaryOutputs.length);
        for (int primaryOutputIndex : primaryOutputs) {
            expanded.add(new SlottedPatternDetails(pattern, slotIndex, primaryOutputIndex));
        }
        return List.copyOf(expanded);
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
            if (current instanceof UniversalPatternDetails universalPattern) {
                current = universalPattern.delegate();
                continue;
            }
            if (current instanceof WrappedPatternDetails wrappedPattern) {
                current = wrappedPattern.delegate();
                continue;
            }
            if (current instanceof SlottedPatternDetails slottedPattern) {
                current = slottedPattern.delegate();
                continue;
            }
            if (current instanceof UniversalSlottedPatternDetails universalSlottedPattern) {
                current = universalSlottedPattern.delegate();
                continue;
            }
            break;
        }
        return 1L;
    }

    public enum WrapperKind {
        WRAPPED,
        SLOTTED,
        UNIVERSAL_SLOTTED
    }

    public record WrapperLayer(WrapperKind kind, int slotIndex, int primaryOutputIndex, String variantKey,
            boolean hideIntegratedCircuitsFromInputs) {
    }

    public record WrapperMetadata(List<WrapperLayer> layers, AEProcessingPattern basePattern) {
        public WrapperMetadata {
            layers = layers == null ? List.of() : List.copyOf(layers);
        }

        public WrapperKind kind() {
            return layers.isEmpty() ? null : layers.get(0).kind();
        }

        public int slotIndex() {
            return layers.isEmpty() ? -1 : layers.get(0).slotIndex();
        }

        public int primaryOutputIndex() {
            return layers.isEmpty() ? 0 : layers.get(0).primaryOutputIndex();
        }

        public List<WrapperLayer> layersOutsideIn() {
            return layers;
        }

        public List<WrapperLayer> layersInsideOut() {
            var reversed = new ArrayList<>(layers);
            Collections.reverse(reversed);
            return List.copyOf(reversed);
        }
    }
}
