package io.github.ydmq.broadenedae.core.primaryoutput;

import java.util.ArrayList;

import org.jetbrains.annotations.Nullable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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

        int outputCount = details.getOutputs().size();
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
        CompoundTag root = readRootTag(patternStack);
        if (normalized.length <= 1) {
            if (root == null) {
                return;
            }
            root.remove(PRIMARY_OUTPUTS_TAG);
            writeRootTag(patternStack, root);
            return;
        }

        root = root == null ? new CompoundTag() : root;
        root.putIntArray(PRIMARY_OUTPUTS_TAG, normalized);
        writeRootTag(patternStack, root);
    }

    public static void updateEncodedPatternMetadata(ItemStack patternStack, int outputCount) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || patternStack.isEmpty()) {
            return;
        }

        CompoundTag root = readRootTag(patternStack);
        if (outputCount > 0) {
            root = root == null ? new CompoundTag() : root;
            root.putInt(OUTPUT_COUNT_TAG, outputCount);
            writeRootTag(patternStack, root);
            return;
        }

        if (root == null) {
            return;
        }
        root.remove(OUTPUT_COUNT_TAG);
        writeRootTag(patternStack, root);
    }

    public static boolean hasMultiplePrimaryOutputs(ItemStack patternStack) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || patternStack.isEmpty()) {
            return false;
        }

        CompoundTag tag = readRootTag(patternStack);
        return tag != null && tag.contains(PRIMARY_OUTPUTS_TAG, 11) && tag.getIntArray(PRIMARY_OUTPUTS_TAG).length > 1;
    }

    public static boolean hasBadgeMetadata(ItemStack stack) {
        if (!FeatureToggles.isAe2AllPrimaryEnabled() || stack.isEmpty()) {
            return false;
        }

        CompoundTag tag = readRootTag(stack);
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

        CompoundTag tag = readRootTag(stack);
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
        CompoundTag root = readRootTag(taggedStack);
        root = root == null ? new CompoundTag() : root;
        root.putBoolean(DISPLAY_MULTI_PRIMARY_TAG, true);
        writeRootTag(taggedStack, root);
        return taggedStack;
    }

    private static int[] readStoredIndices(ItemStack patternStack) {
        if (patternStack.isEmpty()) {
            return EMPTY;
        }

        CompoundTag tag = readRootTag(patternStack);
        if (tag == null || !tag.contains(PRIMARY_OUTPUTS_TAG, 11)) {
            return EMPTY;
        }

        return tag.getIntArray(PRIMARY_OUTPUTS_TAG);
    }

    private static int getStoredOutputCount(ItemStack patternStack) {
        CompoundTag tag = readRootTag(patternStack);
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

    /**
     * Reads the {@code broadenedae} child compound tag, matching 1.20's {@code getTagElement(ROOT_TAG)}
     * (null when the stack carries no such child).
     */
    private static CompoundTag readRootTag(ItemStack patternStack) {
        CompoundTag stackTag = ItemStackData.readOrNull(patternStack);
        if (stackTag == null || !stackTag.contains(ROOT_TAG, Tag.TAG_COMPOUND)) {
            return null;
        }
        return stackTag.getCompound(ROOT_TAG);
    }

    /**
     * Writes a mutated {@code broadenedae} child tag back onto the stack. An emptied root tag (and an
     * emptied stack tag) is removed again, matching 1.20's {@code cleanupRootTag}.
     */
    private static void writeRootTag(ItemStack patternStack, CompoundTag root) {
        if (root == null || root.isEmpty()) {
            ItemStackData.edit(patternStack, stackTag -> stackTag.remove(ROOT_TAG));
            return;
        }
        ItemStackData.edit(patternStack, stackTag -> stackTag.put(ROOT_TAG, root));
    }
}
