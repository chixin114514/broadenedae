package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.List;

import appeng.api.ids.AEComponents;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AEProcessingPattern;

public final class ProcessingPatternDefinitionIo {
    private ProcessingPatternDefinitionIo() {
    }

    public static GenericStack[] inputs(AEProcessingPattern pattern) {
        return read(pattern, true, pattern == null ? null : pattern.getSparseInputs());
    }

    public static GenericStack[] outputs(AEProcessingPattern pattern) {
        return read(pattern, false, pattern == null ? null : pattern.getSparseOutputs());
    }

    private static GenericStack[] read(AEProcessingPattern pattern, boolean sparseInputs, List<GenericStack> fallback) {
        if (pattern == null || pattern.getDefinition() == null) {
            return copy(fallback);
        }

        var encoded = pattern.getDefinition().get(AEComponents.ENCODED_PROCESSING_PATTERN);
        if (encoded == null) {
            return copy(fallback);
        }

        var sparse = sparseInputs ? encoded.sparseInputs() : encoded.sparseOutputs();
        if (sparse == null || sparse.isEmpty()) {
            return copy(fallback);
        }

        var stacks = new GenericStack[sparse.size()];
        boolean hasStack = false;
        for (int i = 0; i < sparse.size(); i++) {
            var stack = sparse.get(i);
            if (stack == null || stack.amount() <= 0L) {
                continue;
            }
            stacks[i] = stack;
            hasStack = true;
        }
        return hasStack ? stacks : copy(fallback);
    }

    private static GenericStack[] copy(List<GenericStack> stacks) {
        return stacks == null ? new GenericStack[0] : stacks.toArray(GenericStack[]::new);
    }
}
