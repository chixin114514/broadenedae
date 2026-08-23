package io.github.ydmq.broadenedae.core.universalpattern;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AEProcessingPattern;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.nbt.CompoundTag;

public final class PatternIoFingerprintSupport {
    private PatternIoFingerprintSupport() {
    }

    public static String ioFingerprint(IPatternDetails details) {
        details = unwrapSlotted(details);
        return "in:" + normalizeInputs(details) + "|out:" + normalizeOutputs(details.getOutputs());
    }

    public static String legacyIoFingerprint(IPatternDetails details) {
        details = unwrapSlotted(details);
        return "in:" + normalizeLegacyInputs(details) + "|out:" + normalizeLegacyOutputs(details.getOutputs());
    }

    private static IPatternDetails unwrapSlotted(IPatternDetails details) {
        return details instanceof UniversalSlottedPatternDetails slotted ? slotted.delegate() : details;
    }

    private static List<String> normalizeInputs(IPatternDetails details) {
        var normalized = new ArrayList<String>();
        if (details instanceof AEProcessingPattern processingPattern) {
            for (var input : ProcessingPatternDefinitionIo.inputs(processingPattern)) {
                if (input != null) {
                    normalized.add(normalizeGenericStack(input));
                }
            }
        } else {
            for (var input : details.getInputs()) {
                if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
                    continue;
                }
                var template = input.getPossibleInputs()[0];
                normalized.add(normalizeGenericStack(
                        new GenericStack(template.what(), template.amount() * input.getMultiplier())));
            }
        }
        Collections.sort(normalized);
        return normalized;
    }

    private static List<String> normalizeOutputs(GenericStack[] outputs) {
        var normalized = new ArrayList<String>();
        for (var output : outputs) {
            if (output != null) {
                normalized.add(normalizeGenericStack(output));
            }
        }
        Collections.sort(normalized);
        return normalized;
    }

    private static String normalizeGenericStack(GenericStack stack) {
        var key = stack.what();
        return "key|" + normalizeKeyTag(key) + "|" + stack.amount();
    }

    private static List<String> normalizeLegacyInputs(IPatternDetails details) {
        var normalized = new ArrayList<String>();
        if (details instanceof AEProcessingPattern processingPattern) {
            for (var input : ProcessingPatternDefinitionIo.inputs(processingPattern)) {
                if (input != null) {
                    normalized.add(normalizeLegacyGenericStack(input));
                }
            }
        } else {
            for (var input : details.getInputs()) {
                if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
                    continue;
                }
                var template = input.getPossibleInputs()[0];
                normalized.add(normalizeLegacyGenericStack(
                        new GenericStack(template.what(), template.amount() * input.getMultiplier())));
            }
        }
        Collections.sort(normalized);
        return normalized;
    }

    private static List<String> normalizeLegacyOutputs(GenericStack[] outputs) {
        var normalized = new ArrayList<String>();
        for (var output : outputs) {
            if (output != null) {
                normalized.add(normalizeLegacyGenericStack(output));
            }
        }
        Collections.sort(normalized);
        return normalized;
    }

    private static String normalizeLegacyGenericStack(GenericStack stack) {
        var key = stack.what();
        if (key instanceof AEItemKey itemKey) {
            return "item|" + itemKey.getId() + "|" + normalizeTag(itemKey.copyTag()) + "|" + stack.amount();
        }
        if (key instanceof AEFluidKey fluidKey) {
            return "fluid|" + fluidKey.getId() + "|" + normalizeTag(fluidKey.copyTag()) + "|" + stack.amount();
        }
        return key + "|" + stack.amount();
    }

    private static String normalizeTag(CompoundTag tag) {
        return tag == null || tag.isEmpty() ? "{}" : tag.copy().toString();
    }

    private static String normalizeKeyTag(AEKey key) {
        if (key == null) {
            return "{}";
        }
        try {
            return key.getClass().getName() + "|" + normalizeTag(key.toTag());
        } catch (RuntimeException exception) {
            return String.valueOf(key);
        }
    }
}
