package io.github.ydmq.broadenedae.compat.jei;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.gtceu.BroadenedAeGtceuConfig;
import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;

@JeiPlugin
public final class BroadenedAeJeiPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_UID = new ResourceLocation(BroadenedAeMod.MOD_ID, "jei_plugin");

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

                var stableWrappers = new ArrayList<Object>();
                for (var recipe : broadenedae$getRecipesFor(recipeManager, recipeType)) {
                    var stableRecipe = bridge.createStableRecipe(recipe);
                    if (stableRecipe != null) {
                        stableWrappers.add(bridge.wrapRecipe(stableRecipe));
                    }
                }

                if (!stableWrappers.isEmpty()) {
                    registration.addRecipes(bridge.getJeiRecipeType(recipeType), stableWrappers);
                    registeredCount += stableWrappers.size();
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
        return (java.util.List) recipeManager.getAllRecipesFor((net.minecraft.world.item.crafting.RecipeType) recipeType);
    }

    private record JeiGtBridge(Class<?> gtRecipeTypeClass, Method getRecipeUiMethod, Method isXeiVisibleMethod,
                               boolean isDevEnv, Method createStableRecipeMethod, Constructor<?> recipeWrapperConstructor,
                               java.util.function.Function<Object, ?> recipeTypeFunction) {
        private static JeiGtBridge create() throws ReflectiveOperationException {
            var gtRecipeTypeClass = Class.forName("com.gregtechceu.gtceu.api.recipe.GTRecipeType");
            var gtRecipeClass = Class.forName("com.gregtechceu.gtceu.api.recipe.GTRecipe");
            var gtRecipeTypeCategoryClass = Class.forName("com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeTypeCategory");
            var gtRecipeWrapperClass = Class.forName("com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper");
            var platformClass = Class.forName("com.lowdragmc.lowdraglib.Platform");

            Method getRecipeUiMethod = gtRecipeTypeClass.getMethod("getRecipeUI");
            Class<?> recipeUiClass = getRecipeUiMethod.getReturnType();
            Method isXeiVisibleMethod = recipeUiClass.getMethod("isXEIVisible");
            boolean isDevEnv = (boolean) platformClass.getMethod("isDevEnv").invoke(null);
            Method createStableRecipeMethod = StableRecipeFactory.class.getMethod("createStableRecipe", gtRecipeClass);
            Constructor<?> recipeWrapperConstructor = gtRecipeWrapperClass.getConstructors()[0];
            Field recipeTypeField = gtRecipeTypeCategoryClass.getField("TYPES");
            Object recipeTypeFunction = recipeTypeField.get(null);
            @SuppressWarnings("unchecked")
            java.util.function.Function<Object, ?> typedRecipeTypeFunction =
                    (java.util.function.Function<Object, ?>) recipeTypeFunction;
            return new JeiGtBridge(gtRecipeTypeClass, getRecipeUiMethod, isXeiVisibleMethod, isDevEnv,
                    createStableRecipeMethod, recipeWrapperConstructor, typedRecipeTypeFunction);
        }

        private boolean isGtRecipeType(Object recipeType) {
            return this.gtRecipeTypeClass.isInstance(recipeType);
        }

        private boolean isRecipeTypeVisible(Object recipeType) throws ReflectiveOperationException {
            if (this.isDevEnv) {
                return true;
            }
            Object recipeUi = this.getRecipeUiMethod.invoke(recipeType);
            return (boolean) this.isXeiVisibleMethod.invoke(recipeUi);
        }

        private Object createStableRecipe(Object recipe) throws ReflectiveOperationException {
            if (!this.createStableRecipeMethod.getParameterTypes()[0].isInstance(recipe)) {
                return null;
            }
            return this.createStableRecipeMethod.invoke(null, recipe);
        }

        private Object wrapRecipe(Object stableRecipe) throws ReflectiveOperationException {
            return this.recipeWrapperConstructor.newInstance(stableRecipe);
        }

        private mezz.jei.api.recipe.RecipeType<Object> getJeiRecipeType(Object recipeType) throws ReflectiveOperationException {
            @SuppressWarnings("unchecked")
            var jeiRecipeType = (mezz.jei.api.recipe.RecipeType<Object>) this.recipeTypeFunction.apply(recipeType);
            return jeiRecipeType;
        }
    }
}
