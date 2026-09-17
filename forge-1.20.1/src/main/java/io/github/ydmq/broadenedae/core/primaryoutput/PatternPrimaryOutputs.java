package io.github.ydmq.broadenedae.core.primaryoutput;

import java.util.ArrayList;

import org.jetbrains.annotations.Nullable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import io.github.ydmq.broadenedae.FeatureToggles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class PatternPrimaryOutputs {
    private static final String ROOT_TAG = "broadenedae";
    private static final String PRIMARY_OUTPUTS_TAG = "primary_outputs";
    private static final String DISPLAY_MULTI_PRIMARY_TAG = "display_multi_primary";
    private static final String OUTPUT_COUNT_TAG = "output_count";
    private static final int[] EMPTY = new int[0];

    private PatternPrimaryOutputs() {
    }

    public static int[] getPrimaryOutputIndices(IPatternDetails details) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled()) {
            return EMPTY;
        }

        int outputCount = details.getOutputs().length;
        if (outputCount <= 0) {
            return EMPTY;
        }

        var definition = details.getDefinition();
        return getPrimaryOutputIndices(definition == null ? ItemStack.EMPTY : definition.toStack(), outputCount);
    }

    public static int[] getPrimaryOutputIndices(ItemStack patternStack, int outputCount) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || outputCount <= 0) {
            return EMPTY;
        }

        if (BroadenedAeConfig.mode() == PrimaryOutputMode.ALL_OUTPUTS_PRIMARY) {
            return allIndices(outputCount);
        }

        return normalize(readStoredIndices(patternStack), outputCount);
    }

    public static void writeSelectedOutputs(ItemStack patternStack, int[] indices) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || patternStack.isEmpty()) {
            return;
        }

        int[] normalized = normalize(indices, Integer.MAX_VALUE);
        CompoundTag root = patternStack.getTagElement(ROOT_TAG);
        if (normalized.length <= 1) {
            if (root == null) {
                return;
            }
            root.remove(PRIMARY_OUTPUTS_TAG);
            cleanupRootTag(patternStack, root);
            return;
        }

        root = patternStack.getOrCreateTagElement(ROOT_TAG);
        root.putIntArray(PRIMARY_OUTPUTS_TAG, normalized);
    }

    public static void updateEncodedPatternMetadata(ItemStack patternStack, int outputCount) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || patternStack.isEmpty()) {
            return;
        }

        CompoundTag root = patternStack.getTagElement(ROOT_TAG);
        if (outputCount > 0) {
            patternStack.getOrCreateTagElement(ROOT_TAG).putInt(OUTPUT_COUNT_TAG, outputCount);
            return;
        }

        if (root == null) {
            return;
        }
        root.remove(OUTPUT_COUNT_TAG);
        cleanupRootTag(patternStack, root);
    }

    public static boolean hasMultiplePrimaryOutputs(ItemStack patternStack) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || patternStack.isEmpty()) {
            return false;
        }

        CompoundTag tag = patternStack.getTagElement(ROOT_TAG);
        return tag != null && tag.contains(PRIMARY_OUTPUTS_TAG, 11) && tag.getIntArray(PRIMARY_OUTPUTS_TAG).length > 1;
    }

    public static boolean hasBadgeMetadata(ItemStack stack) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || stack.isEmpty()) {
            return false;
        }

        CompoundTag tag = stack.getTagElement(ROOT_TAG);
        return tag != null && tag.getBoolean(DISPLAY_MULTI_PRIMARY_TAG);
    }

    public static boolean isMultiPrimaryPattern(ItemStack patternStack, @Nullable Level level) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || patternStack.isEmpty()
                || !PatternDetailsHelper.isEncodedPattern(patternStack)) {
            return false;
        }

        if (hasMultiplePrimaryOutputs(patternStack)) {
            return true;
        }

        if (level == null || BroadenedAeConfig.mode() != PrimaryOutputMode.ALL_OUTPUTS_PRIMARY) {
            return false;
        }
        return getStoredOutputCount(patternStack) > 1;
    }

    public static boolean shouldRenderMultiPrimaryBadge(ItemStack stack, @Nullable Level level) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || stack.isEmpty()) {
            return false;
        }

        CompoundTag tag = stack.getTagElement(ROOT_TAG);
        if (tag != null && tag.getBoolean(DISPLAY_MULTI_PRIMARY_TAG)) {
            return true;
        }

        return isMultiPrimaryPattern(stack, level);
    }

    public static ItemStack markDisplayStack(ItemStack stack) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }

        ItemStack taggedStack = stack.copy();
        taggedStack.getOrCreateTagElement(ROOT_TAG).putBoolean(DISPLAY_MULTI_PRIMARY_TAG, true);
        return taggedStack;
    }

    private static int[] readStoredIndices(ItemStack patternStack) {
        if (patternStack.isEmpty()) {
            return EMPTY;
        }

        CompoundTag tag = patternStack.getTagElement(ROOT_TAG);
        if (tag == null || !tag.contains(PRIMARY_OUTPUTS_TAG, 11)) {
            return EMPTY;
        }

        return tag.getIntArray(PRIMARY_OUTPUTS_TAG);
    }

    private static int getStoredOutputCount(ItemStack patternStack) {
        CompoundTag tag = patternStack.getTagElement(ROOT_TAG);
        if (tag == null || !tag.contains(OUTPUT_COUNT_TAG, 3)) {
            return 0;
        }
        return Math.max(0, tag.getInt(OUTPUT_COUNT_TAG));
    }

    private static int[] allIndices(int outputCount) {
        int[] indices = new int[outputCount];
        for (int i = 0; i < outputCount; i++) {
            indices[i] = i;
        }
        return indices;
    }

    private static int[] normalize(int[] indices, int outputCount) {
        var normalized = new ArrayList<Integer>();
        normalized.add(0);
        if (indices != null) {
            for (int index : indices) {
                if (index <= 0 || index >= outputCount) {
                    continue;
                }
                if (!normalized.contains(index)) {
                    normalized.add(index);
                }
            }
        }

        int[] result = new int[normalized.size()];
        for (int i = 0; i < normalized.size(); i++) {
            result[i] = normalized.get(i);
        }
        return result;
    }

    private static void cleanupRootTag(ItemStack patternStack, CompoundTag root) {
        if (root == null || !root.isEmpty()) {
            return;
        }

        CompoundTag stackTag = patternStack.getTag();
        if (stackTag == null) {
            return;
        }
        stackTag.remove(ROOT_TAG);
        if (stackTag.isEmpty()) {
            patternStack.setTag(null);
        }
    }
}
