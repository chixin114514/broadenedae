package io.github.ydmq.broadenedae.compat.gtceu;

import java.util.List;
import java.util.Objects;

import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A GTCEu machine/recipe-type binding discovered next to a pattern provider, used to constrain
 * which recipes a universal pattern may expand into.
 */
public record WildcardRecipeContext(
        IRecipeLogicMachine machine,
        GTRecipeType recipeType,
        List<ItemStack> extraItems,
        List<FluidStack> extraFluids,
        String bindingKey,
        String displayLabel,
        String signature) {
    public WildcardRecipeContext {
        Objects.requireNonNull(machine, "machine");
        Objects.requireNonNull(recipeType, "recipeType");
        Objects.requireNonNull(extraItems, "extraItems");
        Objects.requireNonNull(extraFluids, "extraFluids");
        Objects.requireNonNull(bindingKey, "bindingKey");
        Objects.requireNonNull(displayLabel, "displayLabel");
        Objects.requireNonNull(signature, "signature");

        extraItems = extraItems.stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .map(ItemStack::copy)
                .toList();
        extraFluids = extraFluids.stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .map(FluidStack::copy)
                .toList();
    }
}
