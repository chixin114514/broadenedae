package io.github.ydmq.broadenedae.compat.jei;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.gtceu.BroadenedAeGtceuConfig;
import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;

@JeiPlugin
public final class BroadenedAeJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_UID =
            ResourceLocation.fromNamespaceAndPath(BroadenedAeMod.MOD_ID, "jei_plugin");
    private static volatile IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (!broadenedae$canRegisterStableRecipes()) {
            return;
        }

        var minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) {
            return;
        }

        try {
            var bridge = JeiGtBridge.create();
            var recipeManager = minecraft.getConnection().getRecipeManager();
            int registeredCount = 0;

            for (var recipeType : BuiltInRegistries.RECIPE_TYPE) {
                if (!bridge.isGtRecipeType(recipeType) || !bridge.isRecipeTypeVisible(recipeType)) {
                    continue;
                }

                var stableRecipes = new ArrayList<Object>();
                for (var recipe : broadenedae$getRecipesFor(recipeManager, recipeType)) {
                    var stableRecipe = bridge.createStableRecipe(recipe);
                    if (stableRecipe != null) {
                        stableRecipes.add(stableRecipe);
                    }
                }

                if (!stableRecipes.isEmpty()) {
                    registration.addRecipes(bridge.getJeiRecipeType(recipeType), stableRecipes);
                    registeredCount += stableRecipes.size();
                }
            }

            BroadenedAeMod.LOGGER.info("Registered {} stable GT JEI recipes with penalty x{}.",
                    registeredCount, BroadenedAeGtceuConfig.penaltyMultiplier());
        } catch (ReflectiveOperationException | LinkageError e) {
            BroadenedAeMod.LOGGER.warn("Skipped stable GT JEI recipe registration because compat bridge setup failed.", e);
        }
    }

    @Override
    public void registerRecipeTransferHandlers(mezz.jei.api.registration.IRecipeTransferRegistration registration) {
        if (!broadenedae$canRegisterStableRecipes()) {
            return;
        }
        try {
            registration.addUniversalRecipeTransferHandler(
                    new WildcardJeiTransferHandler(registration.getTransferHelper()));
        } catch (LinkageError e) {
            BroadenedAeMod.LOGGER.warn("Skipped wildcard JEI transfer handler registration.", e);
        }
        try {
            registration.addUniversalRecipeTransferHandler(
                    new BroadenedAePatternTransferHandler(registration.getTransferHelper()));
        } catch (LinkageError e) {
            BroadenedAeMod.LOGGER.warn("Skipped AE2 pattern terminal JEI transfer handler registration.", e);
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
    }

    /** Mirrors AE2's ingredient visibility check used when a crafting recipe is transferred. */
    static boolean broadenedae$isIngredientVisible(ItemStack stack) {
        var current = runtime;
        if (current == null) {
            return true;
        }
        return current.getIngredientVisibility().isIngredientVisible(VanillaTypes.ITEM_STACK, stack);
    }

    private static boolean broadenedae$canRegisterStableRecipes() {
        return ModList.get().isLoaded("jei")
                && ModList.get().isLoaded("gtceu")
                && ModList.get().isLoaded("ldlib");
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static java.util.List<net.minecraft.world.item.crafting.Recipe<?>> broadenedae$getRecipesFor(
            net.minecraft.world.item.crafting.RecipeManager recipeManager,
            net.minecraft.world.item.crafting.RecipeType<?> recipeType) {
        var recipes = new ArrayList<net.minecraft.world.item.crafting.Recipe<?>>();
        // 1.21 起配方管理器返回 RecipeHolder，稳定样板需要拆包后的 Recipe 本体。
        for (RecipeHolder<?> holder : (java.util.List<RecipeHolder<?>>) recipeManager
                .getAllRecipesFor((net.minecraft.world.item.crafting.RecipeType) recipeType)) {
            recipes.add(holder.value());
        }
        return recipes;
    }

    private record JeiGtBridge(Class<?> gtRecipeTypeClass, Method getCategoryMethod, Method isXeiVisibleMethod,
                               boolean isDevEnv, Method createStableRecipeMethod,
                               java.util.function.Function<Object, ?> recipeTypeFunction) {
        private static JeiGtBridge create() throws ReflectiveOperationException {
            var gtRecipeTypeClass = Class.forName("com.gregtechceu.gtceu.api.recipe.GTRecipeType");
            var gtRecipeClass = Class.forName("com.gregtechceu.gtceu.api.recipe.kind.GTRecipe");
            var gtRecipeCategoryClass = Class.forName("com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeJEICategory");
            var platformClass = Class.forName("com.lowdragmc.lowdraglib.Platform");

            Method getCategoryMethod = gtRecipeTypeClass.getMethod("getCategory");
            Method isXeiVisibleMethod = getCategoryMethod.getReturnType().getMethod("isXEIVisible");
            boolean isDevEnv = (boolean) platformClass.getMethod("isDevEnv").invoke(null);
            Method createStableRecipeMethod = StableRecipeFactory.class.getMethod("createStableRecipe", gtRecipeClass);
            Field recipeTypeField = gtRecipeCategoryClass.getField("TYPES");
            Object recipeTypeFunction = recipeTypeField.get(null);
            @SuppressWarnings("unchecked")
            java.util.function.Function<Object, ?> typedRecipeTypeFunction =
                    (java.util.function.Function<Object, ?>) recipeTypeFunction;
            return new JeiGtBridge(gtRecipeTypeClass, getCategoryMethod, isXeiVisibleMethod, isDevEnv,
                    createStableRecipeMethod, typedRecipeTypeFunction);
        }

        private boolean isGtRecipeType(Object recipeType) {
            return this.gtRecipeTypeClass.isInstance(recipeType);
        }

        private boolean isRecipeTypeVisible(Object recipeType) throws ReflectiveOperationException {
            if (this.isDevEnv) {
                return true;
            }
            return (boolean) this.isXeiVisibleMethod.invoke(this.getCategoryMethod.invoke(recipeType));
        }

        private Object createStableRecipe(Object recipe) throws ReflectiveOperationException {
            if (!this.createStableRecipeMethod.getParameterTypes()[0].isInstance(recipe)) {
                return null;
            }
            return this.createStableRecipeMethod.invoke(null, recipe);
        }

        private mezz.jei.api.recipe.RecipeType<Object> getJeiRecipeType(Object recipeType) throws ReflectiveOperationException {
            @SuppressWarnings("unchecked")
            var jeiRecipeType = (mezz.jei.api.recipe.RecipeType<Object>) this.recipeTypeFunction
                    .apply(this.getCategoryMethod.invoke(recipeType));
            return jeiRecipeType;
        }
    }
}
