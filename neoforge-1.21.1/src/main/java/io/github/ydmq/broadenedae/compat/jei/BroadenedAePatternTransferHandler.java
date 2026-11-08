package io.github.ydmq.broadenedae.compat.jei;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import appeng.api.stacks.GenericStack;
import appeng.core.localization.ItemModText;
import appeng.integration.modules.itemlists.EncodingHelper;
import appeng.menu.me.items.PatternEncodingTermMenu;
import com.gregtechceu.gtceu.api.recipe.kind.GTRecipe;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.eaep.StablePatternMenuHost;
import io.github.ydmq.broadenedae.compat.gtceu.StablePatternMetadata;
import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;

/**
 * JEI "+" transfer into AE2's pattern encoding terminal.
 *
 * <p>AE2 19 no longer ships any JEI integration (its transfer handlers only exist for REI/EMI), so the hook that
 * used to live in {@code mixin/compat/jei/EncodePatternTransferHandlerMixin.java} is registered here instead. The
 * plain (non-stable) paths mirror AE2's own encode handler: a supported crafting/stonecutting recipe is encoded
 * through {@link EncodingHelper#encodeCraftingRecipe}, everything else through
 * {@link EncodingHelper#encodeProcessingRecipe}. Stable GT recipes keep the 1.20.1 layer: the chance tier selected
 * in JEI is rebuilt, encoded with the scaled contents and the pending stable context is pushed back to the menu.
 */
public final class BroadenedAePatternTransferHandler
        implements IUniversalRecipeTransferHandler<PatternEncodingTermMenu> {
    private static final AtomicBoolean FAILURE_LOGGED = new AtomicBoolean();

    private final IRecipeTransferHandlerHelper helper;

    public BroadenedAePatternTransferHandler(IRecipeTransferHandlerHelper helper) {
        this.helper = helper;
    }

    @Override
    public Class<? extends PatternEncodingTermMenu> getContainerClass() {
        return PatternEncodingTermMenu.class;
    }

    @Override
    public Optional<MenuType<PatternEncodingTermMenu>> getMenuType() {
        return Optional.of(PatternEncodingTermMenu.TYPE);
    }

    @Override
    public @Nullable IRecipeTransferError transferRecipe(PatternEncodingTermMenu menu, Object recipe,
            IRecipeSlotsView recipeSlots, Player player, boolean maxTransfer, boolean doTransfer) {
        // JEI 每次布局刷新都会对每条配方调用本方法（doTransfer=false 求按钮可见性）；任何异常都必须
        // 退化为隐藏 "+"，绝不允许把 RecipesGui 连带客户端一起打崩。
        try {
            return broadenedae$transferRecipe(menu, recipe, recipeSlots, doTransfer);
        } catch (Exception | LinkageError e) {
            if (FAILURE_LOGGED.compareAndSet(false, true)) {
                BroadenedAeMod.LOGGER.warn(
                        "Stable AE2 pattern JEI transfer evaluation failed; hiding the transfer button.", e);
            }
            return this.helper.createInternalError();
        }
    }

    private @Nullable IRecipeTransferError broadenedae$transferRecipe(PatternEncodingTermMenu menu, Object recipe,
            IRecipeSlotsView recipeSlots, boolean doTransfer) {
        var craftingHolder = broadenedae$supportedCraftingRecipe(recipe);
        if (craftingHolder != null && !craftingHolder.value().canCraftInDimensions(3, 3)) {
            return this.helper.createUserErrorWithTooltip(ItemModText.RECIPE_TOO_LARGE.text());
        }
        if (!doTransfer) {
            return null;
        }

        if (menu instanceof StablePatternMenuHost stableMenu) {
            stableMenu.broadenedae$clearAndSyncPendingStableContext();
        }

        if (craftingHolder != null) {
            EncodingHelper.encodeCraftingRecipe(menu, craftingHolder, broadenedae$guiIngredientsForCrafting(recipeSlots),
                    BroadenedAeJeiPlugin::broadenedae$isIngredientVisible);
            return null;
        }

        var gtRecipe = broadenedae$extractRecipe(recipe);
        if (gtRecipe != null && StableRecipeFactory.isStableRecipe(gtRecipe)) {
            gtRecipe = broadenedae$resolveDisplayedStableRecipe(gtRecipe);
            if (StableRecipeEncodingHelper.encodeStableProcessingRecipe(menu, gtRecipe)) {
                broadenedae$captureEaepProcessingName(recipe, gtRecipe);
                if (menu instanceof StablePatternMenuHost stableMenu) {
                    var context = StablePatternMetadata.createContext(gtRecipe);
                    if (context != null) {
                        stableMenu.broadenedae$setAndSyncPendingStableContext(context);
                    }
                }
                return null;
            }

            BroadenedAeMod.LOGGER.warn("Stable JEI transfer for {} fell back to default AE2 processing encode.",
                    gtRecipe.id);
        }

        EncodingHelper.encodeProcessingRecipe(menu, broadenedae$ofInputs(recipeSlots), broadenedae$ofOutputs(recipeSlots));
        return null;
    }

    private static @Nullable RecipeHolder<?> broadenedae$supportedCraftingRecipe(Object recipe) {
        if (recipe instanceof RecipeHolder<?> holder && EncodingHelper.isSupportedCraftingRecipe(holder.value())) {
            return holder;
        }
        return null;
    }

    private static List<List<GenericStack>> broadenedae$guiIngredientsForCrafting(IRecipeSlotsView recipeSlots) {
        var slotViews = recipeSlots.getSlotViews();
        var ingredients = new ArrayList<List<GenericStack>>(9);
        for (int slot = 0; slot < 9; slot++) {
            if (slot >= slotViews.size()) {
                ingredients.add(List.of());
                continue;
            }
            ingredients.add(slotViews.get(slot).getItemStacks()
                    .map(GenericStack::fromItemStack)
                    .filter(Objects::nonNull)
                    .toList());
        }
        return ingredients;
    }

    private static List<List<GenericStack>> broadenedae$ofInputs(IRecipeSlotsView recipeSlots) {
        return recipeSlots.getSlotViews(RecipeIngredientRole.INPUT).stream()
                .map(BroadenedAePatternTransferHandler::broadenedae$ofSlot)
                .toList();
    }

    private static List<GenericStack> broadenedae$ofOutputs(IRecipeSlotsView recipeSlots) {
        return recipeSlots.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                .flatMap(slotView -> broadenedae$ofSlot(slotView).stream().limit(1))
                .toList();
    }

    private static List<GenericStack> broadenedae$ofSlot(IRecipeSlotView slotView) {
        return slotView.getAllIngredients()
                .map(BroadenedAePatternTransferHandler::broadenedae$ingredientToStack)
                .filter(Objects::nonNull)
                .toList();
    }

    private static @Nullable GenericStack broadenedae$ingredientToStack(ITypedIngredient<?> ingredient) {
        var itemStack = ingredient.getIngredient(VanillaTypes.ITEM_STACK);
        if (itemStack.isPresent()) {
            return GenericStack.fromItemStack(itemStack.get());
        }
        var fluidStack = ingredient.getIngredient(NeoForgeTypes.FLUID_STACK);
        if (fluidStack.isPresent()) {
            return GenericStack.fromFluidStack(fluidStack.get());
        }
        return null;
    }

    private static @Nullable GTRecipe broadenedae$extractRecipe(Object recipe) {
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

    private static GTRecipe broadenedae$resolveDisplayedStableRecipe(GTRecipe stableRecipe) {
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
