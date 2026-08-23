package io.github.ydmq.broadenedae.compat.gtl;

import java.util.List;
import java.util.Objects;

import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.world.item.ItemStack;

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
