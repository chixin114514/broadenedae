package io.github.ydmq.broadenedae.mixin.compat.gtl;

import java.util.function.Consumer;

import org.gtlcore.gtlcore.data.recipe.processing.SkyTearsAndGregHeart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import net.minecraft.data.recipes.FinishedRecipe;

@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.GTLGTAddon", remap = false)
public class GtlExistingSaveRecipeReloadMixin {
    @Redirect(
            method = "addRecipes",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/gtlcore/gtlcore/data/recipe/processing/SkyTearsAndGregHeart;init(Ljava/util/function/Consumer;)V"))
    private void broadenedae$skipBrokenExistingSaveRecipeReload(Consumer<FinishedRecipe> provider) {
        if (!broadenedae$isAttachedExistingGameplayRun()) {
            SkyTearsAndGregHeart.init(provider);
            return;
        }

        try {
            SkyTearsAndGregHeart.init(provider);
        } catch (RuntimeException exception) {
            BroadenedAeMod.LOGGER.warn(
                    "Skipping GTL existing-save recipe reload failure during attached gameplay bootstrap.",
                    exception);
        }
    }

    private boolean broadenedae$isAttachedExistingGameplayRun() {
        return Boolean.parseBoolean(System.getProperty("broadenedae.gameplay.enabled", "false"))
                && "existing".equals(System.getProperty("broadenedae.gameplay.worldMode", ""));
    }
}
