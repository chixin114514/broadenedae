package io.github.ydmq.broadenedae.core.universalpattern;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.crafting.pattern.AEProcessingPattern;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternMode;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class UniversalPatternSupport {
    private static final ResourceLocation WILDCARD_PATTERN_ID = ResourceLocation.fromNamespaceAndPath(
            BroadenedAeMod.MOD_ID, "universal_pattern");
    private static final ResourceLocation LEGACY_UNIVERSAL_PATTERN_ID = ResourceLocation.fromNamespaceAndPath(
            "universal_pattern", "universal_pattern");
    private static final ResourceLocation LEGACY_WILDCARD_PATTERN_ID = ResourceLocation.fromNamespaceAndPath(
            "wildcard_pattern_reborn", "wildcard_pattern");
    private static final ResourceLocation WILDCARD_PATTERN_CRAFTING_ID = ResourceLocation.fromNamespaceAndPath(
            BroadenedAeMod.MOD_ID, "universal_pattern_crafting");

    private UniversalPatternSupport() {
    }

    public static boolean isWildcardPattern(ItemStack stack) {
        if (!FeatureToggles.isUniversalPatternEnabled() || stack == null || stack.isEmpty()) {
            return false;
        }

        var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return WILDCARD_PATTERN_ID.equals(itemId)
                || WILDCARD_PATTERN_CRAFTING_ID.equals(itemId)
                || LEGACY_UNIVERSAL_PATTERN_ID.equals(itemId)
                || LEGACY_WILDCARD_PATTERN_ID.equals(itemId);
    }

    public static WildcardPatternMode modeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return WildcardPatternMode.PROCESSING;
        }
        return WILDCARD_PATTERN_CRAFTING_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))
                ? WildcardPatternMode.CRAFTING
                : WildcardPatternMode.PROCESSING;
    }

    public static boolean isCraftingWildcardPattern(ItemStack stack) {
        return isWildcardPattern(stack) && modeOf(stack) == WildcardPatternMode.CRAFTING;
    }

    public static boolean shouldKeepByProduct(boolean keepByProduct) {
        return keepByProduct || FeatureToggles.isAe2AllPrimaryEnabled();
    }

    public static IPatternDetails decodeFirstPattern(ItemStack stack, Level level, boolean keepByProduct) {
        if (level == null || !isWildcardPattern(stack)) {
            return null;
        }

        ItemStack definitionStack = stack.copyWithCount(1);
        var compiled = WildcardPatternCompileService.getOrQueue(level, stack, keepByProduct, true, "decoder",
                UniversalPatternSupport.class, null);
        if (compiled != null) {
            var visiblePatterns = compiled.visiblePatterns();
            if (visiblePatterns.isEmpty()) {
                return null;
            }
            return restoreDefinition(clonePattern(visiblePatterns.get(0), level), definitionStack);
        }

        return null;
    }

    public static IPatternDetails decodePreviewPattern(ItemStack stack, Level level, boolean keepByProduct) {
        var compiled = WildcardPatternCompileService.getOrQueue(level, stack, keepByProduct, true, "preview",
                UniversalPatternSupport.class, null);
        var patterns = compiled == null ? List.<IPatternDetails>of() : compiled.visiblePatterns();
        if (patterns.isEmpty()) {
            return null;
        }
        return restoreDefinition(clonePattern(patterns.get(getPreviewIndex(level, patterns.size())), level),
                stack.copyWithCount(1));
    }

    public static List<IPatternDetails> decodePatterns(ItemStack stack, Level level, boolean keepByProduct) {
        return decodePatterns(stack, level, keepByProduct, true);
    }

    public static List<IPatternDetails> decodePatterns(ItemStack stack, Level level, boolean keepByProduct,
            boolean applyRecipeBlacklist) {
        if (level == null || !isWildcardPattern(stack)) {
            return List.of();
        }

        var compiled = WildcardPatternCompileService.getOrQueue(level, stack, keepByProduct, true, "decodePatterns",
                UniversalPatternSupport.class, null);
        if (compiled != null) {
            return applyRecipeBlacklist ? compiled.visiblePatterns() : compiled.rawPatterns();
        }

        return List.of();
    }

    public static IPatternDetails adjustByProduct(IPatternDetails details, Level level, boolean keepByProduct) {
        if (details == null || keepByProduct || !(details instanceof AEProcessingPattern processingPattern)) {
            return details;
        }

        GenericStack primaryOutput = null;
        for (var sparseOutput : ProcessingPatternDefinitionIo.outputs(processingPattern)) {
            if (sparseOutput != null) {
                primaryOutput = sparseOutput;
                break;
            }
        }
        if (primaryOutput == null) {
            return null;
        }

        var encoded = PatternDetailsHelper.encodeProcessingPattern(
                java.util.Arrays.asList(ProcessingPatternDefinitionIo.inputs(processingPattern)),
                List.of(primaryOutput));
        return PatternDetailsHelper.decodePattern(encoded, level);
    }

    public static int getPreviewIndex(Level level, int size) {
        if (size <= 1) {
            return 0;
        }
        long cycle = level != null ? level.getGameTime() / 25L : Util.getMillis() / 1250L;
        return Math.floorMod(cycle, size);
    }

    private static IPatternDetails clonePattern(IPatternDetails pattern, Level level) {
        if (pattern == null || level == null) {
            return pattern;
        }

        ItemStack definitionStack = pattern instanceof UniversalAssemblerPatternDetails assemblerPattern
                ? assemblerPattern.delegateDefinition().toStack()
                : pattern instanceof UniversalPatternDetails universalPattern
                        ? universalPattern.delegateDefinition().toStack()
                        : pattern.getDefinition().toStack();
        return PatternDetailsHelper.decodePattern(definitionStack, level);
    }

    private static IPatternDetails restoreDefinition(IPatternDetails pattern, ItemStack definitionStack) {
        if (pattern == null || definitionStack == null || definitionStack.isEmpty()) {
            return pattern;
        }
        if (pattern instanceof IMolecularAssemblerSupportedPattern assemblerPattern) {
            return new UniversalAssemblerPatternDetails(assemblerPattern, definitionStack);
        }
        return new UniversalPatternDetails(pattern, definitionStack);
    }
}
