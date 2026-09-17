package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.core.localization.GuiText;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.items.misc.WrappedGenericStack;
import io.github.ydmq.broadenedae.client.GuiColdStartProbe;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoDirectIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoTagIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectFluidIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectItemIoComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class WildcardPatternPreviewHelper {
    static final String CACHED_DISPLAY_STACK_KEY = "broadenedae_cached_preview_display";
    static final String CACHED_PATTERN_STACK_KEY = "broadenedae_cached_preview_pattern";
    static final String CACHED_TOOLTIP_LINES_KEY = "broadenedae_cached_preview_tooltip";

    private WildcardPatternPreviewHelper() {
    }

    public static ItemStack getDisplayStack(ItemStack stack, @Nullable Level level) {
        long startedAtNanos = GuiColdStartProbe.startSection();
        try {
            if (level == null || !UniversalPatternSupport.isWildcardPattern(stack)) {
                return ItemStack.EMPTY;
            }

            var candidates = getPreviewCandidates(stack, level);
            if (!candidates.isEmpty()) {
                var details = candidates.get(UniversalPatternSupport.getPreviewIndex(level, candidates.size()));
                ItemStack display = getDisplayStack(details);
                if (!display.isEmpty()) {
                    return display;
                }
            }

            return fallbackPreviewStack(stack);
        } finally {
            GuiColdStartProbe.finishSection("wildcard.preview.display", startedAtNanos);
        }
    }

    public static ItemStack getDisplayStack(@Nullable IPatternDetails details) {
        if (details == null) {
            return ItemStack.EMPTY;
        }

        var primaryOutput = details.getPrimaryOutput();
        var primaryPreview = toDisplayStack(primaryOutput);
        if (!primaryPreview.isEmpty()) {
            return primaryPreview;
        }

        for (var output : details.getOutputs()) {
            var preview = toDisplayStack(output);
            if (!preview.isEmpty()) {
                return preview;
            }
        }

        return createPatternViewStack(details);
    }

    public static ItemStack createPatternViewStack(@Nullable IPatternDetails details) {
        if (details == null) {
            return ItemStack.EMPTY;
        }

        if (details instanceof AECraftingPattern) {
            return details.getDefinition() == null ? ItemStack.EMPTY : details.getDefinition().toStack(1);
        }

        if (details instanceof AEProcessingPattern processingPattern) {
            return PatternDetailsHelper.encodeProcessingPattern(
                    java.util.Arrays.asList(ProcessingPatternDefinitionIo.inputs(processingPattern)),
                    java.util.Arrays.asList(ProcessingPatternDefinitionIo.outputs(processingPattern)));
        }

        var inputs = new java.util.ArrayList<GenericStack>();
        for (var input : details.getInputs()) {
            if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
                continue;
            }

            var template = input.getPossibleInputs()[0];
            inputs.add(new GenericStack(template.what(), template.amount() * input.getMultiplier()));
        }

        var outputs = new java.util.ArrayList<GenericStack>();
        for (var output : details.getOutputs()) {
            if (output != null) {
                outputs.add(new GenericStack(output.what(), output.amount()));
            }
        }

        if (outputs.isEmpty()) {
            return ItemStack.EMPTY;
        }

        return PatternDetailsHelper.encodeProcessingPattern(inputs, outputs);
    }

    public static @Nullable IPatternDetails selectPreviewPattern(List<IPatternDetails> patterns, @Nullable Level level) {
        if (patterns == null || patterns.isEmpty()) {
            return null;
        }

        int startIndex = UniversalPatternSupport.getPreviewIndex(level, patterns.size());
        for (int offset = 0; offset < patterns.size(); offset++) {
            var details = patterns.get(Math.floorMod(startIndex + offset, patterns.size()));
            if (!getDisplayStack(details).isEmpty() || !createPatternViewStack(details).isEmpty()) {
                return details;
            }
        }

        return patterns.get(startIndex);
    }

    public static List<IPatternDetails> getPreviewCandidates(ItemStack stack, @Nullable Level level) {
        long startedAtNanos = GuiColdStartProbe.startSection();
        try {
        if (level == null || !UniversalPatternSupport.isWildcardPattern(stack)) {
            return List.of();
        }

        WildcardPatternCompileService.pump(level, 250_000L);
        var compiled = WildcardPatternCompileService.getOrQueue(level, stack,
                UniversalPatternSupport.shouldKeepByProduct(false), true, "preview",
                WildcardPatternPreviewHelper.class, null);
        return compiled == null ? List.of() : compiled.visiblePatterns();
        } finally {
            GuiColdStartProbe.finishSection("wildcard.preview.decode_candidates", startedAtNanos);
        }
    }

    public static void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> lines) {
        long startedAtNanos = GuiColdStartProbe.startSection();
        try {
        if (level == null || !ItemStackData.has(stack) || !UniversalPatternSupport.isWildcardPattern(stack) || hasPatternPreview(lines)) {
            return;
        }

        var candidates = getPreviewCandidates(stack, level);
        if (!candidates.isEmpty()) {
            List<String> tooltipLines = buildTooltipLines(stack, candidates.get(0));
            if (!tooltipLines.isEmpty()) {
                for (String line : tooltipLines) {
                    lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
                }
                return;
            }
        }

        ItemStack fallback = fallbackPreviewStack(stack);
        if (!fallback.isEmpty()) {
            lines.add(Component.literal(fallback.getHoverName().getString()).withStyle(ChatFormatting.GRAY));
        }
        } finally {
            GuiColdStartProbe.finishSection("wildcard.preview.tooltip", startedAtNanos);
        }
    }

    public static void invalidateCachedPreview(ItemStack stack) {
        CompoundTag tag = ItemStackData.readOrNull(stack);
        if (tag == null) {
            return;
        }

        stripCachedPreviewData(tag);
        ItemStackData.write(stack, tag);
    }

    public static void stripCachedPreviewData(CompoundTag tag) {
        if (tag == null) {
            return;
        }
        tag.remove(CACHED_DISPLAY_STACK_KEY);
        tag.remove(CACHED_PATTERN_STACK_KEY);
        tag.remove(CACHED_TOOLTIP_LINES_KEY);
    }

    private static Component getStackComponent(GenericStack stack) {
        var amountInfo = stack.what().formatAmount(stack.amount(), AmountFormat.FULL);
        return Component.literal(amountInfo + " x ").append(stack.what().getDisplayName());
    }

    private static List<String> buildTooltipLines(ItemStack stack, IPatternDetails details) {
        var lines = new java.util.ArrayList<String>();
        var isCrafting = details instanceof AECraftingPattern;
        var canSubstitute = isCrafting && ((AECraftingPattern) details).canSubstitute();
        var canSubstituteItems = isCrafting && WildcardPatternLogic.on(stack).canSubstituteItems();
        var canSubstituteFluids = isCrafting && WildcardPatternLogic.on(stack).canSubstituteFluids();

        var label = (isCrafting ? GuiText.Crafts.text() : GuiText.Produces.text()).getString() + ": ";
        var and = " " + GuiText.And.text().getString() + " ";
        var with = GuiText.With.text().getString() + ": ";

        boolean first = true;
        for (var output : details.getOutputs()) {
            if (output == null) {
                continue;
            }
            lines.add((first ? label : and) + getStackComponent(output).getString());
            first = false;
        }

        first = true;
        for (var input : details.getInputs()) {
            if (input == null || input.getPossibleInputs().length == 0 || input.getPossibleInputs()[0] == null) {
                continue;
            }

            var primaryInputTemplate = input.getPossibleInputs()[0];
            var primaryInput = new GenericStack(primaryInputTemplate.what(),
                    primaryInputTemplate.amount() * input.getMultiplier());
            lines.add((first ? with : and) + getStackComponent(primaryInput).getString());
            first = false;
        }

        if (isCrafting) {
            // 1.20's GuiText.Substitute label ("Using Substitutions: Yes/No") has no enum successor in
            // AE2 19; its surviving lang entries are the ready-made on/off phrases, which say the same
            // thing without the label/value shape.
            lines.add(Component.translatable(canSubstitute
                    ? "gui.tooltips.ae2.SubstitutionsOn"
                    : "gui.tooltips.ae2.SubstitutionsOff").getString());
            lines.add(Component.translatable("wildcard_pattern_reborn.ui.sub_items").getString() + ": "
                    + Component.translatable(canSubstituteItems
                            ? "wildcard_pattern_reborn.ui.yes"
                            : "wildcard_pattern_reborn.ui.no").getString());
            lines.add(Component.translatable("wildcard_pattern_reborn.ui.sub_fluids").getString() + ": "
                    + Component.translatable(canSubstituteFluids
                            ? "wildcard_pattern_reborn.ui.yes"
                            : "wildcard_pattern_reborn.ui.no").getString());
            lines.add(Component.translatable("wildcard_pattern_reborn.ui.crafting_note").getString());
        }
        return List.copyOf(lines);
    }

    private static ItemStack fallbackPreviewStack(ItemStack stack) {
        if (stack.isEmpty() || !UniversalPatternSupport.isWildcardPattern(stack)) {
            return ItemStack.EMPTY;
        }

        WildcardPatternLogic logic = WildcardPatternLogic.on(stack);
        if (logic.getMode() == WildcardPatternMode.CRAFTING) {
            ItemStack sample = logic.getCraftingOutput().sample();
            return sample.isEmpty() ? stack.copy() : sample.copyWithCount(1);
        }

        for (WildcardIoComponent component : logic.getOutputs()) {
            ItemStack representative = representativeStack(component);
            if (!representative.isEmpty()) {
                return representative;
            }
        }

        return stack.copy();
    }

    private static ItemStack representativeStack(WildcardIoComponent component) {
        if (component instanceof DirectItemIoComponent direct) {
            return direct.template();
        }
        if (component instanceof AutoDirectIoComponent autoDirect) {
            if (!autoDirect.template().isEmpty()) {
                return autoDirect.template();
            }
            return autoDirect.fluid() == null ? ItemStack.EMPTY : new ItemStack(autoDirect.fluid().getBucket());
        }
        if (component instanceof AutoTagIoComponent autoTag) {
            return autoTag.sample();
        }
        if (component instanceof DirectFluidIoComponent directFluid) {
            return directFluid.fluid() == null ? ItemStack.EMPTY : new ItemStack(directFluid.fluid().getBucket());
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack toDisplayStack(@Nullable GenericStack output) {
        if (output == null || output.what() == null || output.amount() <= 0) {
            return ItemStack.EMPTY;
        }

        if (output.what() instanceof AEItemKey itemKey) {
            return itemKey.toStack((int) Math.max(1L, Math.min(Integer.MAX_VALUE, output.amount())));
        }

        return WrappedGenericStack.wrap(output.what(), Math.max(1L, output.amount()));
    }

    private static boolean hasPatternPreview(List<Component> lines) {
        var crafts = GuiText.Crafts.text().getString();
        var produces = GuiText.Produces.text().getString();
        for (var line : lines) {
            var raw = line.getString();
            if (raw.startsWith(crafts) || raw.startsWith(produces)) {
                return true;
            }
        }
        return false;
    }
}
