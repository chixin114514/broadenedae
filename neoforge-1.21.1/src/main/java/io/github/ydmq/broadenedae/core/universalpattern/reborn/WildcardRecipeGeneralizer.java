package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.material.ChemicalHelper;
import com.gregtechceu.gtceu.api.material.material.Material;
import com.gregtechceu.gtceu.api.fluid.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.recipe.kind.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

import io.github.ydmq.broadenedae.core.nbt.FluidStackData;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoDirectIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoTagIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectFluidIoComponent;

/**
 * Turns a concrete {@link GTRecipe} into generalized wildcard editor rows: contents that share the
 * recipe's dominant (prefix, material) family become category rows ({@code tag_io}); circuits and
 * off-material contents stay exact rows ({@code direct_io}).
 */
public final class WildcardRecipeGeneralizer {
    public record GeneralizedRows(List<WildcardIoComponent> inputs, List<WildcardIoComponent> outputs) {
    }

    private record ItemEntry(ItemStack rep, long amount, boolean circuit) {
    }

    private record FluidEntry(Fluid fluid, long amount, @Nullable CompoundTag tag) {
    }

    private WildcardRecipeGeneralizer() {
    }

    /** @return null when the recipe carries no item/fluid contents at all. */
    public static @Nullable GeneralizedRows generalize(@Nullable GTRecipe recipe) {
        if (recipe == null) {
            return null;
        }
        var itemInputs = new ArrayList<ItemEntry>();
        collectItems(itemInputs, recipe.getInputContents(ItemRecipeCapability.CAP));
        collectItems(itemInputs, recipe.getTickInputContents(ItemRecipeCapability.CAP));
        var itemOutputs = new ArrayList<ItemEntry>();
        collectItems(itemOutputs, recipe.getOutputContents(ItemRecipeCapability.CAP));
        collectItems(itemOutputs, recipe.getTickOutputContents(ItemRecipeCapability.CAP));
        var fluidInputs = new ArrayList<FluidEntry>();
        collectFluids(fluidInputs, recipe.getInputContents(FluidRecipeCapability.CAP));
        collectFluids(fluidInputs, recipe.getTickInputContents(FluidRecipeCapability.CAP));
        var fluidOutputs = new ArrayList<FluidEntry>();
        collectFluids(fluidOutputs, recipe.getOutputContents(FluidRecipeCapability.CAP));
        collectFluids(fluidOutputs, recipe.getTickOutputContents(FluidRecipeCapability.CAP));

        Material dominant = findDominantMaterial(itemOutputs, itemInputs);

        var inputs = new ArrayList<WildcardIoComponent>();
        for (var entry : itemInputs) {
            inputs.add(toItemRow(entry, dominant));
        }
        for (var entry : fluidInputs) {
            inputs.add(toFluidRow(entry, dominant));
        }
        var outputs = new ArrayList<WildcardIoComponent>();
        for (var entry : itemOutputs) {
            outputs.add(toItemRow(entry, dominant));
        }
        for (var entry : fluidOutputs) {
            outputs.add(toFluidRow(entry, dominant));
        }
        if (inputs.isEmpty() && outputs.isEmpty()) {
            return null;
        }
        return new GeneralizedRows(inputs, outputs);
    }

    private static void collectItems(List<ItemEntry> target, @Nullable List<Content> contents) {
        if (contents == null) {
            return;
        }
        for (var content : contents) {
            if (content != null) {
                collectItemContent(target, content.content);
            }
        }
    }

    private static void collectItemContent(List<ItemEntry> target, @Nullable Object content) {
        if (content == null) {
            return;
        }
        if (content instanceof Content nested) {
            collectItemContent(target, nested.content);
            return;
        }
        if (content instanceof SizedIngredient sized) {
            ItemStack rep = firstNonEmpty(sized.ingredient().getItems());
            if (!rep.isEmpty()) {
                boolean circuit = isCircuit(rep);
                target.add(new ItemEntry(rep.copyWithCount(1),
                        circuit ? 1L : Math.max(1L, sized.count()), circuit));
            }
            return;
        }
        if (content instanceof Ingredient ingredient) {
            ItemStack rep = firstNonEmpty(ingredient.getItems());
            if (!rep.isEmpty()) {
                boolean circuit = isCircuit(rep);
                target.add(new ItemEntry(rep.copyWithCount(1),
                        circuit ? 1L : Math.max(1L, rep.getCount()), circuit));
            }
            return;
        }
        if (content instanceof ItemStack stack) {
            if (!stack.isEmpty()) {
                boolean circuit = isCircuit(stack);
                target.add(new ItemEntry(stack.copyWithCount(1),
                        circuit ? 1L : Math.max(1L, stack.getCount()), circuit));
            }
            return;
        }
        if (content instanceof Collection<?> collection) {
            for (var element : collection) {
                collectItemContent(target, element);
            }
            return;
        }
        if (content instanceof Object[] array) {
            for (var element : array) {
                collectItemContent(target, element);
            }
        }
    }

    private static void collectFluids(List<FluidEntry> target, @Nullable List<Content> contents) {
        if (contents == null) {
            return;
        }
        for (var content : contents) {
            if (content != null) {
                collectFluidContent(target, content.content);
            }
        }
    }

    private static void collectFluidContent(List<FluidEntry> target, @Nullable Object content) {
        if (content == null) {
            return;
        }
        if (content instanceof Content nested) {
            collectFluidContent(target, nested.content);
            return;
        }
        if (content instanceof FluidStack stack) {
            if (!stack.isEmpty()) {
                target.add(new FluidEntry(stack.getFluid(), Math.max(1L, stack.getAmount()),
                        FluidStackData.extraTag(stack)));
            }
            return;
        }
        if (content instanceof SizedFluidIngredient sized) {
            for (var candidate : sized.getFluids()) {
                if (candidate != null && !candidate.isEmpty()) {
                    target.add(new FluidEntry(candidate.getFluid(), Math.max(1L, candidate.getAmount()),
                            FluidStackData.extraTag(candidate)));
                    return;
                }
            }
            return;
        }
        if (content instanceof FluidIngredient ingredient) {
            for (var candidate : ingredient.getStacks()) {
                if (candidate != null && !candidate.isEmpty()) {
                    target.add(new FluidEntry(candidate.getFluid(), Math.max(1L, candidate.getAmount()),
                            FluidStackData.extraTag(candidate)));
                    return;
                }
            }
            return;
        }
        if (content instanceof Collection<?> collection) {
            for (var element : collection) {
                collectFluidContent(target, element);
            }
            return;
        }
        if (content instanceof Object[] array) {
            for (var element : array) {
                collectFluidContent(target, element);
            }
        }
    }

    private static @Nullable Material findDominantMaterial(List<ItemEntry> outputs, List<ItemEntry> inputs) {
        Material dominant = scanDominant(outputs);
        return dominant != null ? dominant : scanDominant(inputs);
    }

    private static @Nullable Material scanDominant(List<ItemEntry> entries) {
        for (var entry : entries) {
            if (entry.circuit() || ChemicalHelper.getPrefix(entry.rep().getItem()) == null) {
                continue;
            }
            var materialStack = ChemicalHelper.getMaterialStack(entry.rep());
            if (materialStack != null && materialStack.material() != null) {
                return materialStack.material();
            }
        }
        return null;
    }

    private static WildcardIoComponent toItemRow(ItemEntry entry, @Nullable Material dominant) {
        if (!entry.circuit() && dominant != null
                && ChemicalHelper.getPrefix(entry.rep().getItem()) != null) {
            var materialStack = ChemicalHelper.getMaterialStack(entry.rep());
            if (materialStack != null && materialStack.material() == dominant) {
                return new AutoTagIoComponent(entry.rep().copyWithCount(1),
                        WildcardPatternTag.fromItem(entry.rep().getItem()), entry.amount());
            }
        }
        return new AutoDirectIoComponent(entry.rep().copyWithCount(1), null, null, entry.amount());
    }

    private static WildcardIoComponent toFluidRow(FluidEntry entry, @Nullable Material dominant) {
        if (dominant != null && ChemicalHelper.getMaterial(entry.fluid()) == dominant) {
            FluidStorageKey key = findFluidKey(dominant, entry.fluid());
            if (key != null) {
                return new AutoTagIoComponent(
                        DirectFluidIoComponent.makeFluidCarrierStack(entry.fluid(), entry.tag()),
                        WildcardPatternTag.fluid(key), entry.amount());
            }
        }
        return new AutoDirectIoComponent(ItemStack.EMPTY, entry.fluid(), entry.tag(), entry.amount());
    }

    private static @Nullable FluidStorageKey findFluidKey(Material material, Fluid fluid) {
        for (FluidStorageKey key : FluidStorageKey.allKeys()) {
            if (WildcardPatternTag.resolveFluid(material, key) == fluid) {
                return key;
            }
        }
        return null;
    }

    private static boolean isCircuit(ItemStack stack) {
        return IntCircuitBehaviour.isIntegratedCircuit(stack);
    }

    private static ItemStack firstNonEmpty(ItemStack @Nullable [] stacks) {
        if (stacks == null) {
            return ItemStack.EMPTY;
        }
        for (var stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
