package io.github.ydmq.broadenedae.compat.gtceu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;

public final class StableRecipeFactory {
    private static final int GUARANTEED_CHANCE = ChanceLogic.getMaxChancedValue();
    private static final String STABLE_ID_SUFFIX = "__broadenedae";
    private static final String DATA_STABLE_KEY = "broadenedae.stable";
    private static final String DATA_SOURCE_RECIPE_ID_KEY = "broadenedae.source_recipe_id";
    private static final String DATA_BATCH_SCALE_KEY = "broadenedae.batch_scale";
    private static final String DATA_INPUT_SCALE_KEY = "broadenedae.input_scale";
    private static final String DATA_PENALTY_KEY = "broadenedae.penalty";
    private static final String DATA_CHANCE_TIER_KEY = "broadenedae.chance_tier";
    private static final String DATA_ORIGINAL_VOLTAGE_KEY =
            "org.gtlcore.gtlcore.api.capability.recipe.RecipeCapabilityMachine.original_voltage";
    private static final String DATA_CIRCUIT_LEGACY_KEY = "broadenedae.circuit";

    private StableRecipeFactory() {
    }

    public static boolean hasStableVariant(GTRecipe recipe) {
        return FeatureToggles.isAe2StableChanceEnabled()
                && (hasProbabilisticContent(recipe.outputs) || hasProbabilisticContent(recipe.tickOutputs));
    }

    public static boolean isStableRecipe(GTRecipe recipe) {
        return FeatureToggles.isAe2StableChanceEnabled()
                && recipe != null && recipe.data != null && recipe.data.getBoolean(DATA_STABLE_KEY);
    }

    public static ResourceLocation getSourceRecipeId(GTRecipe recipe) {
        if (recipe == null) {
            return null;
        }
        if (!isStableRecipe(recipe) || recipe.data == null || !recipe.data.contains(DATA_SOURCE_RECIPE_ID_KEY)) {
            return recipe.id;
        }
        return ResourceLocation.tryParse(recipe.data.getString(DATA_SOURCE_RECIPE_ID_KEY));
    }

    public static GTRecipe createStableRecipe(GTRecipe recipe) {
        return createStableRecipe(recipe, BroadenedAeGtceuConfig.penaltyMultiplier());
    }

    public static GTRecipe createStableRecipeForChanceTier(GTRecipe recipe, int chanceTier) {
        return createStableRecipe(recipe, BroadenedAeGtceuConfig.penaltyMultiplier(), chanceTier);
    }

    public static GTRecipe createStableRecipe(GTRecipe recipe, int penaltyMultiplier) {
        return createStableRecipe(recipe, penaltyMultiplier, -1);
    }

    public static GTRecipe createStableRecipe(GTRecipe recipe, int penaltyMultiplier, int chanceTier) {
        if (!FeatureToggles.isAe2StableChanceEnabled() || recipe == null || !hasStableVariant(recipe)) {
            return null;
        }

        int normalizedPenalty = Math.max(1, penaltyMultiplier);
        int recipeTier = RecipeHelper.getRecipeEUtTier(recipe);
        int normalizedChanceTier = chanceTier < 0 ? recipeTier : chanceTier;
        int batchScale = getBatchScale(recipe, recipeTier, normalizedChanceTier);
        int inputScale = safeMultiply(batchScale, normalizedPenalty);
        var stableRecipe = new GTRecipe(recipe.recipeType,
                createStableId(recipe.id, batchScale, inputScale, normalizedPenalty, normalizedChanceTier, recipeTier),
                copyScaledContents(recipe.inputs, inputScale),
                copyStableContents(recipe.outputs, batchScale, inputScale, recipeTier, normalizedChanceTier),
                copyScaledContents(recipe.tickInputs, inputScale),
                copyStableContents(recipe.tickOutputs, batchScale, inputScale, recipeTier, normalizedChanceTier),
                new HashMap<>(recipe.inputChanceLogics),
                new HashMap<>(),
                new HashMap<>(recipe.tickInputChanceLogics),
                new HashMap<>(),
                new ArrayList<>(recipe.conditions),
                new ArrayList<>(recipe.ingredientActions),
                copyData(recipe.id, recipe.data, batchScale, inputScale, normalizedPenalty, normalizedChanceTier),
                safeMultiply(recipe.duration, inputScale),
                recipe.isFuel);
        stableRecipe.parallels = recipe.parallels;
        stableRecipe.ocTier = recipe.ocTier;
        copyOriginalVoltage(recipe, stableRecipe);
        return stableRecipe;
    }

    private static ResourceLocation createStableId(ResourceLocation originalId, int batchScale, int inputScale,
            int penaltyMultiplier, int chanceTier, int recipeTier) {
        String namespace = originalId.getNamespace();
        String path = originalId.getPath() + STABLE_ID_SUFFIX + "_b" + batchScale + "_i" + inputScale + "_p"
                + penaltyMultiplier;
        if (chanceTier > recipeTier) {
            path += "_ct" + chanceTier;
        }
        return new ResourceLocation(namespace, path);
    }

    public static int getStableChanceTier(GTRecipe recipe) {
        if (!isStableRecipe(recipe) || recipe.data == null || !recipe.data.contains(DATA_CHANCE_TIER_KEY)) {
            return -1;
        }
        return recipe.data.getInt(DATA_CHANCE_TIER_KEY);
    }

    private static CompoundTag copyData(ResourceLocation sourceRecipeId, CompoundTag original, int batchScale, int inputScale,
            int penaltyMultiplier, int chanceTier) {
        CompoundTag data = original == null ? new CompoundTag() : original.copy();
        data.putBoolean(DATA_STABLE_KEY, true);
        data.putString(DATA_SOURCE_RECIPE_ID_KEY, sourceRecipeId.toString());
        data.putInt(DATA_BATCH_SCALE_KEY, batchScale);
        data.putInt(DATA_INPUT_SCALE_KEY, inputScale);
        data.putInt(DATA_PENALTY_KEY, penaltyMultiplier);
        data.putInt(DATA_CHANCE_TIER_KEY, chanceTier);
        data.remove(DATA_CIRCUIT_LEGACY_KEY);
        return data;
    }

    private static Map<RecipeCapability<?>, List<Content>> copyScaledContents(
            Map<RecipeCapability<?>, List<Content>> source,
            int scale) {
        var copied = new HashMap<RecipeCapability<?>, List<Content>>();
        for (var entry : source.entrySet()) {
            var capability = entry.getKey();
            var contents = new ArrayList<Content>(entry.getValue().size());
            for (var content : entry.getValue()) {
                var modifier = ContentModifier.multiplier(isNonConsumableInput(content) ? 1 : scale);
                var scaledContent = copyContent(capability, content, modifier, content.chance, content.maxChance,
                        content.tierChanceBoost);
                if (scaledContent != null) {
                    contents.add(scaledContent);
                }
            }
            if (!contents.isEmpty()) {
                copied.put(capability, contents);
            }
        }
        return copied;
    }

    private static Map<RecipeCapability<?>, List<Content>> copyStableContents(
            Map<RecipeCapability<?>, List<Content>> source,
            int batchScale,
            int inputScale,
            int recipeTier,
            int chanceTier) {
        var copied = new HashMap<RecipeCapability<?>, List<Content>>();
        for (var entry : source.entrySet()) {
            var capability = entry.getKey();
            var contents = new ArrayList<Content>(entry.getValue().size());
            for (var content : entry.getValue()) {
                double multiplier = isProbabilistic(content)
                        ? getStableChanceMultiplier(content, batchScale, recipeTier, chanceTier)
                        : inputScale;
                if (multiplier <= 0D) {
                    continue;
                }

                var scaledContent = copyContent(capability, content, ContentModifier.multiplier(multiplier),
                        GUARANTEED_CHANCE, GUARANTEED_CHANCE, 0);
                if (scaledContent != null) {
                    contents.add(scaledContent);
                }
            }
            if (!contents.isEmpty()) {
                copied.put(capability, contents);
            }
        }
        return copied;
    }

    private static boolean hasProbabilisticContent(Map<RecipeCapability<?>, List<Content>> source) {
        for (var contents : source.values()) {
            for (var content : contents) {
                if (isProbabilistic(content)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isProbabilistic(Content content) {
        return content != null && content.chance > 0 && !isGuaranteed(content);
    }

    private static boolean isNonConsumableInput(Content content) {
        return content != null && content.chance == 0;
    }

    private static boolean isGuaranteed(Content content) {
        if (content == null) {
            return true;
        }
        if (content.maxChance <= 0) {
            return true;
        }
        return content.chance >= content.maxChance || content.chance >= GUARANTEED_CHANCE;
    }

    private static Content copyContent(RecipeCapability<?> capability, Content original, ContentModifier modifier,
            int chance, int maxChance, int tierChanceBoost) {
        Object scaledContent;
        try {
            scaledContent = capability.copyContent(original.content, modifier);
        } catch (RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to scale GT content for capability {} in stable recipe generation.",
                    capability.name, exception);
            return null;
        }

        if (scaledContent == null || isEmpty(capability, scaledContent)) {
            return null;
        }

        return new Content(scaledContent, chance, maxChance, tierChanceBoost, original.slotName, original.uiName);
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static boolean isEmpty(RecipeCapability<?> capability, Object content) {
        try {
            return ((RecipeCapability) capability).calculateAmount(List.of(content)) <= 0;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static int getBatchScale(GTRecipe recipe, int recipeTier, int chanceTier) {
        long scale = 1L;
        scale = mergeBatchScale(scale, recipe.outputs, recipeTier, chanceTier);
        scale = mergeBatchScale(scale, recipe.tickOutputs, recipeTier, chanceTier);
        return scale > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) scale;
    }

    private static long mergeBatchScale(long currentScale, Map<RecipeCapability<?>, List<Content>> source,
            int recipeTier, int chanceTier) {
        long merged = currentScale;
        for (var entry : source.entrySet()) {
            for (var content : entry.getValue()) {
                long requiredScale = getRequiredBatchScale(entry.getKey(), content, recipeTier, chanceTier);
                merged = lcm(merged, requiredScale);
            }
        }
        return merged;
    }

    private static double getStableChanceMultiplier(Content content, int batchScale, int recipeTier, int chanceTier) {
        int effectiveChance = getEffectiveChance(content, recipeTier, chanceTier);
        if (effectiveChance <= 0 || batchScale <= 0 || content.maxChance <= 0) {
            return 0D;
        }
        return (double) batchScale * effectiveChance / content.maxChance;
    }

    private static long getRequiredBatchScale(RecipeCapability<?> capability, Content content, int recipeTier,
            int chanceTier) {
        if (!isProbabilistic(content)) {
            return 1L;
        }

        int effectiveChance = getEffectiveChance(content, recipeTier, chanceTier);
        if (effectiveChance <= 0 || content.maxChance <= 0) {
            return 1L;
        }

        long denominator = content.maxChance;
        long numerator = effectiveChance;
        long gcd = gcd(denominator, numerator);
        denominator /= gcd;

        long amount = extractAmount(capability, content.content);
        long amountGcd = gcd(denominator, amount);
        return denominator / Math.max(1L, amountGcd);
    }

    private static int getEffectiveChance(Content content, int recipeTier, int chanceTier) {
        int chance = content.chance;
        if (chanceTier > recipeTier) {
            chance += (chanceTier - recipeTier) * content.tierChanceBoost;
        }
        if (content.maxChance > 0) {
            chance = Math.min(content.maxChance, chance);
        }
        return Math.max(0, chance);
    }

    private static long extractAmount(RecipeCapability<?> capability, Object content) {
        if (capability == ItemRecipeCapability.CAP && content instanceof net.minecraft.world.item.ItemStack stack) {
            return Math.max(1, stack.getCount());
        }
        return 1L;
    }

    private static void copyOriginalVoltage(GTRecipe source, GTRecipe target) {
        if (source == null || source.data == null) {
            return;
        }
        if (!source.data.contains(DATA_ORIGINAL_VOLTAGE_KEY)) {
            return;
        }
        target.data.putLong(DATA_ORIGINAL_VOLTAGE_KEY,
                source.data.getLong(DATA_ORIGINAL_VOLTAGE_KEY));
    }

    private static long gcd(long left, long right) {
        long a = Math.abs(left);
        long b = Math.abs(right);
        while (b != 0L) {
            long next = a % b;
            a = b;
            b = next;
        }
        return a == 0L ? 1L : a;
    }

    private static long lcm(long left, long right) {
        if (left <= 0L) {
            return Math.max(1L, right);
        }
        if (right <= 0L) {
            return left;
        }
        try {
            return Math.multiplyExact(left / gcd(left, right), right);
        } catch (ArithmeticException ignored) {
            return Long.MAX_VALUE;
        }
    }

    private static int safeMultiply(int left, int right) {
        try {
            return Math.multiplyExact(left, right);
        } catch (ArithmeticException ignored) {
            return Integer.MAX_VALUE;
        }
    }
}
