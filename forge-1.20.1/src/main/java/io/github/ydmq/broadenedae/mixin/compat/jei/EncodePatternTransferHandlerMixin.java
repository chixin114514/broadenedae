package io.github.ydmq.broadenedae.mixin.compat.jei;

import java.lang.reflect.Field;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;

import appeng.integration.modules.jei.transfer.EncodePatternTransferHandler;
import appeng.integration.modules.jeirei.EncodingHelper;
import appeng.menu.me.items.PatternEncodingTermMenu;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Recipe;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.eaep.StablePatternMenuHost;
import io.github.ydmq.broadenedae.compat.gtceu.StablePatternMetadata;
import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;
import io.github.ydmq.broadenedae.compat.jei.StableJeiChanceTierState;
import io.github.ydmq.broadenedae.compat.jei.StableRecipeEncodingHelper;

@Mixin(value = EncodePatternTransferHandler.class, priority = 900, remap = false)
abstract class EncodePatternTransferHandlerMixin<T extends PatternEncodingTermMenu> {
    @Inject(method = "transferRecipe(Lappeng/menu/me/items/PatternEncodingTermMenu;Ljava/lang/Object;Lmezz/jei/api/gui/ingredient/IRecipeSlotsView;Lnet/minecraft/world/entity/player/Player;ZZ)Lmezz/jei/api/recipe/transfer/IRecipeTransferError;",
            at = @At("HEAD"), cancellable = true)
    private void broadenedae$encodeStableRecipe(T menu, Object recipe, IRecipeSlotsView recipeSlotsView,
            Player player, boolean maxTransfer, boolean doTransfer,
            CallbackInfoReturnable<IRecipeTransferError> cir) {
        if (!doTransfer) {
            return;
        }

        if (menu instanceof StablePatternMenuHost stableMenu) {
            stableMenu.broadenedae$clearAndSyncPendingStableContext();
        }

        if (recipe instanceof Recipe<?> minecraftRecipe && EncodingHelper.isSupportedCraftingRecipe(minecraftRecipe)) {
            return;
        }

        var gtRecipe = extractRecipe(recipe);
        if (!StableRecipeFactory.isStableRecipe(gtRecipe)) {
            return;
        }

        gtRecipe = broadenedae$resolveDisplayedStableRecipe(player, gtRecipe);
        if (StableRecipeEncodingHelper.encodeStableProcessingRecipe(menu, gtRecipe)) {
            broadenedae$captureEaepProcessingName(recipe, gtRecipe);
            if (menu instanceof StablePatternMenuHost stableMenu) {
                var context = StablePatternMetadata.createContext(gtRecipe);
                if (context != null) {
                    stableMenu.broadenedae$setAndSyncPendingStableContext(context);
                }
            }
            cir.setReturnValue(null);
            return;
        }

        BroadenedAeMod.LOGGER.warn("Stable JEI transfer for {} fell back to default AE2 processing encode.", gtRecipe.id);
    }

    private static GTRecipe extractRecipe(Object recipe) {
        if (recipe instanceof GTRecipe gtRecipe) {
            return gtRecipe;
        }
        if (recipe instanceof GTRecipeWrapper wrapper) {
            return wrapper.recipe;
        }
        if (recipe == null) {
            return null;
        }

        try {
            Field field = recipe.getClass().getDeclaredField("recipe");
            field.setAccessible(true);
            Object extracted = field.get(recipe);
            if (extracted instanceof GTRecipe gtRecipe) {
                return gtRecipe;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        return null;
    }

    private static GTRecipe broadenedae$resolveDisplayedStableRecipe(Player player, GTRecipe stableRecipe) {
        if (stableRecipe == null || !StableRecipeFactory.isStableRecipe(stableRecipe)) {
            return stableRecipe;
        }

        int fallbackTier = StableRecipeFactory.getStableChanceTier(stableRecipe);
        int selectedTier = StableJeiChanceTierState.getSelectedTier(stableRecipe.id, fallbackTier);
        if (selectedTier < 0) {
            return stableRecipe;
        }

        var sourceRecipe = StableJeiChanceTierState.findSourceRecipe(stableRecipe);
        if (sourceRecipe == null) {
            BroadenedAeMod.LOGGER.warn("Could not resolve source recipe for stable JEI transfer {}.", stableRecipe.id);
            return stableRecipe;
        }

        var rebuilt = StableRecipeFactory.createStableRecipe(sourceRecipe, selectedTier);
        return rebuilt == null ? stableRecipe : rebuilt;
    }

    private static void broadenedae$captureEaepProcessingName(Object originalRecipe, GTRecipe resolvedStableRecipe) {
        try {
            Class<?> configClass = Class.forName("com.extendedae_plus.util.uploadPattern.RecipeTypeNameConfig");
            String searchKey = null;

            if (resolvedStableRecipe != null) {
                searchKey = broadenedae$invokeEaepSearchKey(configClass, "mapGTCEuRecipeToSearchKey",
                        resolvedStableRecipe);
            }

            if ((searchKey == null || searchKey.isBlank()) && originalRecipe != null) {
                searchKey = broadenedae$invokeEaepSearchKey(configClass, "deriveSearchKeyFromUnknownRecipe",
                        originalRecipe);
            }

            if (searchKey != null && !searchKey.isBlank()) {
                configClass.getMethod("setLastProcessingName", String.class).invoke(null, searchKey);
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    private static String broadenedae$invokeEaepSearchKey(Class<?> configClass, String methodName, Object recipe) {
        try {
            return (String) configClass.getMethod(methodName, Object.class).invoke(null, recipe);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }
}
