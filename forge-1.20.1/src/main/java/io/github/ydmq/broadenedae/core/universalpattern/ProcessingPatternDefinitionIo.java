package io.github.ydmq.broadenedae.core.universalpattern;

import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AEProcessingPattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public final class ProcessingPatternDefinitionIo {
    private ProcessingPatternDefinitionIo() {
    }

    public static GenericStack[] inputs(AEProcessingPattern pattern) {
        return read(pattern, "in", pattern.getSparseInputs());
    }

    public static GenericStack[] outputs(AEProcessingPattern pattern) {
        return read(pattern, "out", pattern.getSparseOutputs());
    }

    private static GenericStack[] read(AEProcessingPattern pattern, String key, GenericStack[] fallback) {
        if (pattern == null || pattern.getDefinition() == null) {
            return copy(fallback);
        }

        CompoundTag tag = pattern.getDefinition().copyTag();
        if (tag == null || !tag.contains(key, Tag.TAG_LIST)) {
            return copy(fallback);
        }

        var list = tag.getList(key, Tag.TAG_COMPOUND);
        if (list.isEmpty()) {
            return copy(fallback);
        }

        var stacks = new GenericStack[list.size()];
        boolean hasStack = false;
        for (int i = 0; i < list.size(); i++) {
            var entry = list.getCompound(i);
            if (entry.isEmpty()) {
                continue;
            }
            GenericStack stack = GenericStack.readTag(entry);
            if (stack != null && stack.amount() > 0L) {
                stacks[i] = stack;
                hasStack = true;
            }
        }
        return hasStack ? stacks : copy(fallback);
    }

    private static GenericStack[] copy(GenericStack[] stacks) {
        return stacks == null ? new GenericStack[0] : java.util.Arrays.copyOf(stacks, stacks.length);
    }
}
