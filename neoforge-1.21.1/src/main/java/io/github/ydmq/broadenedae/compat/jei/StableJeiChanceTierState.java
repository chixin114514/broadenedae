package io.github.ydmq.broadenedae.compat.jei;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.gregtechceu.gtceu.api.recipe.kind.GTRecipe;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import io.github.ydmq.broadenedae.compat.gtceu.BroadenedAeGtceuConfig;
import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;

public final class StableJeiChanceTierState {
    private static final Map<ResourceLocation, Integer> SELECTED_TIERS = new ConcurrentHashMap<>();
    private static Object lastConnection;

    private StableJeiChanceTierState() {
    }

    public static void setSelectedTier(ResourceLocation recipeId, int tier) {
        if (recipeId == null || tier < 0) {
            return;
        }
        broadenedae$refreshSession();
        SELECTED_TIERS.put(recipeId, tier);
    }

    public static int getSelectedTier(ResourceLocation recipeId, int fallbackTier) {
        if (recipeId == null) {
            return fallbackTier;
        }
        broadenedae$refreshSession();
        return Math.max(0, SELECTED_TIERS.getOrDefault(recipeId, fallbackTier));
    }

    public static GTRecipe getDisplayRecipe(GTRecipe recipe, int selectedTier) {
        if (!StableRecipeFactory.isStableRecipe(recipe)) {
            return recipe;
        }

        var sourceRecipe = findSourceRecipe(recipe);
        if (sourceRecipe == null) {
            return recipe;
        }

        var adjustedRecipe = StableRecipeFactory.createStableRecipe(sourceRecipe,
                BroadenedAeGtceuConfig.penaltyMultiplier(), selectedTier);
        return adjustedRecipe == null ? recipe : adjustedRecipe;
    }

    public static GTRecipe findSourceRecipe(GTRecipe stableRecipe) {
        if (stableRecipe == null) {
            return null;
        }

        var sourceRecipeId = StableRecipeFactory.getSourceRecipeId(stableRecipe);
        if (sourceRecipeId == null) {
            return stableRecipe;
        }

        var minecraft = Minecraft.getInstance();
        var connection = minecraft.getConnection();
        if (connection == null) {
            broadenedae$refreshSession();
            return null;
        }

        broadenedae$refreshSession();
        for (var recipe : connection.getRecipeManager().getAllRecipesFor(stableRecipe.recipeType)) {
            if (sourceRecipeId.equals(recipe.id())) {
                return recipe.value();
            }
        }
        return null;
    }

    private static void broadenedae$refreshSession() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == lastConnection) {
            return;
        }
        SELECTED_TIERS.clear();
        lastConnection = connection;
    }
}
