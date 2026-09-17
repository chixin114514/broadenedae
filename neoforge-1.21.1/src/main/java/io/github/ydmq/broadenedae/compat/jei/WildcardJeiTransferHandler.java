package io.github.ydmq.broadenedae.compat.jei;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import com.gregtechceu.gtceu.api.recipe.kind.GTRecipe;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIContainer;

import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import org.jetbrains.annotations.Nullable;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.FeatureToggles;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRecipeGeneralizer;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.WildcardCombinedIOFancyConfigurator;

/**
 * JEI "+" transfer for the wildcard pattern editor: writes the generalized (prefix-family) form of a
 * GT recipe into the currently open editor page. Registered as a universal handler over LDLib's
 * {@link ModularUIContainer}; every non-wildcard-editor LDLib GUI (e.g. GT machines) is filtered out
 * inside {@link #transferRecipe} via an internal error, which hides the button entirely.
 */
public final class WildcardJeiTransferHandler implements IUniversalRecipeTransferHandler<ModularUIContainer> {
    private static final AtomicBoolean FAILURE_LOGGED = new AtomicBoolean();

    private final IRecipeTransferHandlerHelper helper;

    public WildcardJeiTransferHandler(IRecipeTransferHandlerHelper helper) {
        this.helper = helper;
    }

    @Override
    public Class<? extends ModularUIContainer> getContainerClass() {
        return ModularUIContainer.class;
    }

    @Override
    public Optional<MenuType<ModularUIContainer>> getMenuType() {
        return Optional.empty(); // LDLib's ModularUIContainer has no registered MenuType (super(null, windowID)).
    }

    @Override
    public @Nullable IRecipeTransferError transferRecipe(ModularUIContainer container, Object recipe,
            IRecipeSlotsView recipeSlots, Player player, boolean maxTransfer, boolean doTransfer) {
        // JEI 每次布局刷新都会对每条配方调用本方法（doTransfer=false 求按钮可见性）；任何异常都必须
        // 退化为隐藏 "+"，绝不允许把 RecipesGui 连带客户端一起打崩。
        try {
            return transferRecipeInner(container, recipe, player, doTransfer);
        } catch (Exception | LinkageError e) {
            if (FAILURE_LOGGED.compareAndSet(false, true)) {
                BroadenedAeMod.LOGGER.warn("Wildcard JEI transfer evaluation failed; hiding the transfer button.", e);
            }
            return this.helper.createInternalError();
        }
    }

    private @Nullable IRecipeTransferError transferRecipeInner(ModularUIContainer container, Object recipe,
            Player player, boolean doTransfer) {
        if (!FeatureToggles.isUniversalPatternEnabled()) {
            return this.helper.createInternalError();
        }
        GTRecipe gtRecipe = extractRecipe(recipe);
        if (gtRecipe == null) {
            return this.helper.createInternalError();
        }
        var owner = findConfigurator(container);
        if (owner == null || !owner.isProcessingMode()) {
            return this.helper.createInternalError();
        }
        var rows = WildcardRecipeGeneralizer.generalize(gtRecipe);
        if (rows == null) {
            return this.helper.createUserErrorWithTooltip(
                    Component.translatable("wildcard_pattern_reborn.jei.cannot_generalize"));
        }
        if (!doTransfer) {
            return null;
        }
        owner.applyJeiGeneralizedRows(rows.inputs(), rows.outputs());
        return null;
    }

    private static @Nullable WildcardCombinedIOFancyConfigurator findConfigurator(ModularUIContainer container) {
        var ui = container.getModularUI();
        if (ui == null) {
            return null;
        }
        for (var widget : ui.getFlatWidgetCollection()) {
            if (widget instanceof WildcardCombinedIOFancyConfigurator.CombinedRootGroup rootGroup) {
                return rootGroup.owner();
            }
        }
        return null;
    }

    private static @Nullable GTRecipe extractRecipe(Object recipe) {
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
}
