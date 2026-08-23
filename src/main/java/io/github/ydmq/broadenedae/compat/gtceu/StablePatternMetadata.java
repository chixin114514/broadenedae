package io.github.ydmq.broadenedae.compat.gtceu;

import java.lang.reflect.Array;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.util.ConfigInventory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.BroadenedAeMod;

public final class StablePatternMetadata {
    public static final String TARGET_RECIPE_ID_KEY = "broadenedae.target_recipe_id";
    public static final String OUTPUT_FINGERPRINT_KEY = "broadenedae.output_fingerprint";
    public static final String CHANCE_TIER_KEY = "broadenedae.chance_tier";

    private StablePatternMetadata() {
    }

    public static StablePatternContext createContext(GTRecipe stableRecipe) {
        var sourceRecipeId = StableRecipeFactory.getSourceRecipeId(stableRecipe);
        if (sourceRecipeId == null) {
            return null;
        }

        return new StablePatternContext(
                sourceRecipeId,
                fingerprint(describeRecipeInputs(stableRecipe, true)),
                fingerprint(describeRecipeOutputs(stableRecipe)),
                StableRecipeFactory.getStableChanceTier(stableRecipe));
    }

    public static ResourceLocation readTargetRecipeId(ItemStack patternStack) {
        if (patternStack == null || patternStack.isEmpty() || !patternStack.hasTag()) {
            return null;
        }

        String raw = patternStack.getTag().getString(TARGET_RECIPE_ID_KEY);
        return raw.isBlank() ? null : ResourceLocation.tryParse(raw);
    }

    public static String readOutputFingerprint(ItemStack patternStack) {
        if (patternStack == null || patternStack.isEmpty() || !patternStack.hasTag()) {
            return "";
        }

        return patternStack.getTag().getString(OUTPUT_FINGERPRINT_KEY);
    }

    public static int readChanceTier(ItemStack patternStack) {
        if (patternStack == null || patternStack.isEmpty() || !patternStack.hasTag()) {
            return -1;
        }

        return patternStack.getTag().contains(CHANCE_TIER_KEY) ? patternStack.getTag().getInt(CHANCE_TIER_KEY) : -1;
    }

    public static boolean isTaggedStablePattern(ItemStack patternStack) {
        return readTargetRecipeId(patternStack) != null;
    }

    public static StablePatternContext readContext(ItemStack patternStack) {
        var targetRecipeId = readTargetRecipeId(patternStack);
        if (targetRecipeId == null || patternStack == null || patternStack.isEmpty()) {
            return null;
        }

        String outputFingerprint = readOutputFingerprint(patternStack);
        if (outputFingerprint.isBlank()) {
            return null;
        }

        try {
            var details = PatternDetailsHelper.decodePattern(patternStack, null);
            if (details == null) {
                return null;
            }
            return new StablePatternContext(targetRecipeId,
                    fingerprint(describePatternInputs(details)),
                    outputFingerprint,
                    readChanceTier(patternStack));
        } catch (RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to decode tagged stable pattern while snapshotting re-encode context.",
                    exception);
            return null;
        }
    }

    public static void writePatternMetadata(ItemStack patternStack, StablePatternContext context) {
        if (patternStack == null || patternStack.isEmpty() || context == null) {
            return;
        }

        CompoundTag tag = patternStack.getOrCreateTag();
        tag.putString(TARGET_RECIPE_ID_KEY, context.targetRecipeId().toString());
        tag.putString(OUTPUT_FINGERPRINT_KEY, context.outputFingerprint());
        if (context.chanceTier() >= 0) {
            tag.putInt(CHANCE_TIER_KEY, context.chanceTier());
        } else {
            tag.remove(CHANCE_TIER_KEY);
        }
    }

    public static String fingerprint(ConfigInventory inventory, boolean ignoreIntegratedCircuits) {
        return fingerprint(describeConfigInventory(inventory, ignoreIntegratedCircuits));
    }

    public static String fingerprint(List<String> entries) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String entry : entries) {
                digest.update(entry.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '\n');
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Missing SHA-256 support", exception);
        }
    }

    public static List<String> describeConfigInventory(ConfigInventory inventory, boolean ignoreIntegratedCircuits) {
        if (inventory == null) {
            return List.of();
        }

        var entries = new ArrayList<String>(inventory.size());
        for (int slot = 0; slot < inventory.size(); slot++) {
            var stack = inventory.getStack(slot);
            if (stack != null) {
                addGenericEntry(entries, stack, ignoreIntegratedCircuits);
            }
        }
        entries.sort(String::compareTo);
        return entries;
    }

    public static List<String> describePatternInputs(IPatternDetails details) {
        if (details == null) {
            return List.of();
        }

        if (details instanceof AEProcessingPattern processingPattern) {
            return describeGenericStackArray(processingPattern.getSparseInputs(), true);
        }

        var entries = new ArrayList<String>();
        for (var input : details.getInputs()) {
            if (input == null) {
                continue;
            }

            long multiplier = Math.max(1L, input.getMultiplier());
            for (var possibleInput : input.getPossibleInputs()) {
                if (possibleInput == null || possibleInput.amount() <= 0L) {
                    continue;
                }

                long amount = safeMultiply(possibleInput.amount(), multiplier);
                addGenericEntry(entries, new GenericStack(possibleInput.what(), amount), true);
            }
        }
        entries.sort(String::compareTo);
        return entries;
    }

    public static List<String> describePatternOutputs(IPatternDetails details) {
        return details == null ? List.of() : describeGenericStackArray(details.getOutputs(), false);
    }

    public static List<String> describeRecipeInputs(GTRecipe recipe, boolean ignoreIntegratedCircuits) {
        if (recipe == null) {
            return List.of();
        }

        var entries = new ArrayList<String>();
        appendRecipeContents(entries, recipe.inputs, ignoreIntegratedCircuits);
        appendRecipeContents(entries, recipe.tickInputs, ignoreIntegratedCircuits);
        entries.sort(String::compareTo);
        return entries;
    }

    public static List<String> describeRecipeOutputs(GTRecipe recipe) {
        if (recipe == null) {
            return List.of();
        }

        var entries = new ArrayList<String>();
        appendRecipeContents(entries, recipe.outputs, false);
        appendRecipeContents(entries, recipe.tickOutputs, false);
        entries.sort(String::compareTo);
        return entries;
    }

    public static boolean outputsMatch(List<String> patternOutputs, List<String> candidateOutputs) {
        if (patternOutputs.equals(candidateOutputs)) {
            return true;
        }

        return patternOutputs.size() == 1 && candidateOutputs.contains(patternOutputs.get(0));
    }

    private static List<String> describeGenericStackArray(GenericStack[] stacks, boolean ignoreIntegratedCircuits) {
        if (stacks == null || stacks.length == 0) {
            return List.of();
        }

        var entries = new ArrayList<String>(stacks.length);
        for (var stack : stacks) {
            addGenericEntry(entries, stack, ignoreIntegratedCircuits);
        }
        entries.sort(String::compareTo);
        return entries;
    }

    private static void appendRecipeContents(List<String> entries, Map<?, List<Content>> source,
            boolean ignoreIntegratedCircuits) {
        if (source == null || source.isEmpty()) {
            return;
        }

        for (var contents : source.values()) {
            for (var content : contents) {
                addRecipeContentEntry(entries, content == null ? null : content.content, ignoreIntegratedCircuits);
            }
        }
    }

    private static void addRecipeContentEntry(List<String> entries, Object content, boolean ignoreIntegratedCircuits) {
        if (content == null) {
            return;
        }
        if (content instanceof ItemStack stack) {
            addItemStackEntry(entries, stack, ignoreIntegratedCircuits);
            return;
        }
        if (content instanceof FluidStack stack) {
            addFluidStackEntry(entries, stack);
            return;
        }
        if (content instanceof net.minecraftforge.fluids.FluidStack stack) {
            addForgeFluidStackEntry(entries, stack);
            return;
        }
        if (content instanceof Collection<?> collection) {
            for (var element : collection) {
                addRecipeContentEntry(entries, element, ignoreIntegratedCircuits);
            }
            return;
        }
        if (content instanceof Object[] array) {
            for (var element : array) {
                addRecipeContentEntry(entries, element, ignoreIntegratedCircuits);
            }
            return;
        }
        if (content.getClass().isArray()) {
            int length = Array.getLength(content);
            for (int i = 0; i < length; i++) {
                addRecipeContentEntry(entries, Array.get(content, i), ignoreIntegratedCircuits);
            }
        }
    }

    private static void addGenericEntry(List<String> entries, GenericStack stack, boolean ignoreIntegratedCircuits) {
        if (stack == null || stack.amount() <= 0) {
            return;
        }

        AEKey key = stack.what();
        if (key instanceof AEItemKey itemKey) {
            addItemKeyEntry(entries, itemKey, stack.amount(), ignoreIntegratedCircuits);
            return;
        }
        if (key instanceof AEFluidKey fluidKey) {
            entries.add(entry("fluid", fluidKey.getId(), fluidKey.copyTag(), stack.amount()));
        }
    }

    private static void addItemStackEntry(List<String> entries, ItemStack stack, boolean ignoreIntegratedCircuits) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        if (ignoreIntegratedCircuits && IntCircuitBehaviour.isIntegratedCircuit(stack)) {
            return;
        }

        entries.add(entry("item", AEItemKey.of(stack).getId(), stack.getTag(), stack.getCount()));
    }

    private static void addFluidStackEntry(List<String> entries, FluidStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        entries.add(entry("fluid", BuiltInRegistries.FLUID.getKey(stack.getFluid()),
                stack.hasTag() ? stack.getTag() : null, stack.getAmount()));
    }

    private static void addForgeFluidStackEntry(List<String> entries, net.minecraftforge.fluids.FluidStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }

        entries.add(entry("fluid", BuiltInRegistries.FLUID.getKey(stack.getFluid()),
                stack.hasTag() ? stack.getTag() : null, stack.getAmount()));
    }

    private static void addItemKeyEntry(List<String> entries, AEItemKey itemKey, long amount,
            boolean ignoreIntegratedCircuits) {
        if (itemKey == null || amount <= 0) {
            return;
        }

        if (ignoreIntegratedCircuits && IntCircuitBehaviour.isIntegratedCircuit(itemKey.toStack(1))) {
            return;
        }

        entries.add(entry("item", itemKey.getId(), itemKey.copyTag(), amount));
    }

    private static String entry(String type, ResourceLocation id, CompoundTag tag, long amount) {
        String tagText = tag == null || tag.isEmpty() ? "" : tag.toString();
        return type + "|" + id + "|" + tagText + "|" + amount;
    }

    private static long safeMultiply(long left, long right) {
        try {
            return Math.multiplyExact(left, right);
        } catch (ArithmeticException ignored) {
            return Long.MAX_VALUE;
        }
    }
}
