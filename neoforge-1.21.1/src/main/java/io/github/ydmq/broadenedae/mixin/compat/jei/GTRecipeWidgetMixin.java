package io.github.ydmq.broadenedae.mixin.compat.jei;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gregtechceu.gtceu.api.recipe.kind.GTRecipe;
import com.gregtechceu.gtceu.integration.xei.widgets.GTRecipeWidget;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;

import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;
import io.github.ydmq.broadenedae.compat.jei.StableJeiChanceTierState;

@Mixin(value = GTRecipeWidget.class, remap = false)
abstract class GTRecipeWidgetMixin {
    @Shadow
    @Final
    @Mutable
    private GTRecipe recipe;

    @Shadow
    @Final
    private List<LabelWidget> recipeParaTexts;

    @Shadow
    private int tier;

    @Shadow
    private LabelWidget voltageTextWidget;

    @Unique
    private GTRecipe broadenedae$baseStableRecipe;

    @Shadow
    private void setRecipeWidget() {
    }

    @Shadow
    private void initializeRecipeTextWidget() {
    }

    @Shadow
    private void addButtons() {
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void broadenedae$captureStableBaseRecipe(GTRecipe recipe, CallbackInfo ci) {
        if (StableRecipeFactory.isStableRecipe(recipe)) {
            this.broadenedae$baseStableRecipe = recipe;
        }
    }

    @Inject(method = "setRecipeOC", at = @At("TAIL"))
    private void broadenedae$rebuildStableRecipeWidget(int button, boolean perfectOc, CallbackInfo ci) {
        var baseStableRecipe = this.broadenedae$baseStableRecipe;
        if (baseStableRecipe == null || !StableRecipeFactory.isStableRecipe(baseStableRecipe)) {
            return;
        }

        StableJeiChanceTierState.setSelectedTier(baseStableRecipe.id, this.tier);
        var displayRecipe = StableJeiChanceTierState.getDisplayRecipe(baseStableRecipe, this.tier);
        if (displayRecipe == null || broadenedae$hasSameRecipeId(displayRecipe, this.recipe)) {
            return;
        }

        this.recipe = displayRecipe;
        this.recipeParaTexts.clear();
        this.voltageTextWidget = null;
        ((GTRecipeWidget) (Object) this).clearAllWidgets();
        this.setRecipeWidget();
        this.initializeRecipeTextWidget();
        this.addButtons();
    }

    @Unique
    private static boolean broadenedae$hasSameRecipeId(GTRecipe left, GTRecipe right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        return left.id.equals(right.id);
    }
}
