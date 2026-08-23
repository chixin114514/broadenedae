package io.github.ydmq.broadenedae.core.universalpattern;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.crafting.pattern.AEProcessingPattern;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class WildcardPatternGuiSummary {
    private static final int TOOLTIP_PREVIEW_LIMIT = 4;

    private WildcardPatternGuiSummary() {
    }

    public static Summary analyze(List<IPatternDetails> rawPatterns) {
        var visiblePatterns = new ArrayList<IPatternDetails>(rawPatterns.size());
        var removedLabels = new LinkedHashSet<String>();

        for (var details : rawPatterns) {
            if (details instanceof AECraftingPattern) {
                visiblePatterns.add(details);
                continue;
            }
            var ruleMatch = UniversalPatternLegalityFilter.matchesKnownRuleWithoutContext(details);
            if (Boolean.FALSE.equals(ruleMatch)) {
                removedLabels.add(describe(details));
                continue;
            }

            visiblePatterns.add(details);
        }

        return new Summary(rawPatterns.size(), List.copyOf(visiblePatterns), List.copyOf(removedLabels));
    }

    public static String describe(IPatternDetails details) {
        String input = describeInput(details);
        String output = describeOutput(details);
        if (input == null && output == null) {
            return UniversalPatternLegalityFilter.ioFingerprint(details);
        }
        if (input == null) {
            return output;
        }
        if (output == null) {
            return input;
        }
        String compact = compactTransform(input, output);
        return compact != null ? compact : input + " -> " + output;
    }

    private static String describeInput(IPatternDetails details) {
        if (details instanceof AEProcessingPattern processingPattern) {
            for (var input : ProcessingPatternDefinitionIo.inputs(processingPattern)) {
                var text = describeGenericStack(input);
                if (text != null) {
                    return text;
                }
            }
            return null;
        }

        for (var input : details.getInputs()) {
            if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
                continue;
            }
            var template = input.getPossibleInputs()[0];
            return describeGenericStack(new GenericStack(template.what(), template.amount() * input.getMultiplier()));
        }

        return null;
    }

    private static String describeOutput(IPatternDetails details) {
        for (var output : details.getOutputs()) {
            var text = describeGenericStack(output);
            if (text != null) {
                return text;
            }
        }
        return null;
    }

    private static String describeGenericStack(GenericStack stack) {
        if (stack == null || stack.what() == null || stack.amount() <= 0) {
            return null;
        }

        AEKey key = stack.what();
        if (key instanceof AEItemKey itemKey) {
            ItemStack itemStack = itemKey.toStack((int) Math.min(Integer.MAX_VALUE, stack.amount()));
            return itemStack.getHoverName().getString();
        }
        if (key instanceof AEFluidKey fluidKey) {
            return fluidKey.getDisplayName().getString();
        }
        return key.getDisplayName().getString();
    }

    private static String compactTransform(String input, String output) {
        if (input == null || output == null || input.equals(output)) {
            return null;
        }

        int prefixLength = 0;
        int shared = Math.min(input.length(), output.length());
        while (prefixLength < shared && input.charAt(prefixLength) == output.charAt(prefixLength)) {
            prefixLength++;
        }

        if (prefixLength < 2 || prefixLength == input.length() || prefixLength == output.length()) {
            return null;
        }

        String prefix = input.substring(0, prefixLength).trim();
        String inputSuffix = input.substring(prefixLength).trim();
        String outputSuffix = output.substring(prefixLength).trim();
        if (prefix.isEmpty() || inputSuffix.isEmpty() || outputSuffix.isEmpty()) {
            return null;
        }

        return prefix + " (" + inputSuffix + "->" + outputSuffix + ")";
    }

    public record Summary(int rawCount, List<IPatternDetails> visiblePatterns, List<String> removedLabels) {
        public boolean hasRemovedPatterns() {
            return !this.removedLabels.isEmpty();
        }

        public String availableText() {
            return Component.translatable("wildcard_pattern_reborn.ui.preview_counts",
                    this.visiblePatterns.size(), Math.max(0, this.rawCount - this.visiblePatterns.size())).getString();
        }

        public String summaryText() {
            if (!hasRemovedPatterns()) {
                return "";
            }
            return Component.translatable("wildcardpatterngtlcompat.gui.filtered.count", this.removedLabels.size())
                    .getString();
        }

        public Component[] previewTooltipLines() {
            if (!hasRemovedPatterns()) {
                return new Component[0];
            }

            var lines = new ArrayList<Component>();
            lines.add(Component.translatable("wildcardpatterngtlcompat.gui.filtered.header", this.removedLabels.size())
                    .withStyle(ChatFormatting.YELLOW));

            int limit = Math.min(this.removedLabels.size(), TOOLTIP_PREVIEW_LIMIT);
            for (int index = 0; index < limit; index++) {
                lines.add(Component.literal("- " + this.removedLabels.get(index)).withStyle(ChatFormatting.GRAY));
            }

            int remaining = this.removedLabels.size() - limit;
            if (remaining > 0) {
                lines.add(Component.translatable("wildcardpatterngtlcompat.gui.filtered.more", remaining)
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            lines.add(Component.translatable("wildcardpatterngtlcompat.gui.filtered.shift")
                    .withStyle(ChatFormatting.AQUA));

            return lines.toArray(Component[]::new);
        }

        public Component[] expandedTooltipLines() {
            if (!hasRemovedPatterns()) {
                return new Component[0];
            }

            var lines = new ArrayList<Component>();
            lines.add(Component.translatable("wildcardpatterngtlcompat.gui.filtered.header", this.removedLabels.size())
                    .withStyle(ChatFormatting.YELLOW));
            for (var label : this.removedLabels) {
                lines.add(Component.literal("- " + label).withStyle(ChatFormatting.GRAY));
            }

            return lines.toArray(Component[]::new);
        }
    }
}
