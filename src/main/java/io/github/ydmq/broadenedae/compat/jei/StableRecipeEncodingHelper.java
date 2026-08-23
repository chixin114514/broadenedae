package io.github.ydmq.broadenedae.compat.jei;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.integration.modules.jeirei.EncodingHelper;
import appeng.menu.me.items.PatternEncodingTermMenu;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.compat.gtceu.StableRecipeFactory;

public final class StableRecipeEncodingHelper {
    private StableRecipeEncodingHelper() {
    }

    public static boolean encodeStableProcessingRecipe(PatternEncodingTermMenu menu, GTRecipe recipe) {
        if (!StableRecipeFactory.isStableRecipe(recipe)) {
            return false;
        }

        var inputs = buildInputs(recipe);
        var outputs = buildOutputs(recipe);
        if (inputs.isEmpty() || outputs.isEmpty()) {
            BroadenedAeMod.LOGGER.warn("Skipped stable JEI encoding for {} because generated inputs or outputs were empty.",
                    recipe.id);
            return false;
        }

        EncodingHelper.encodeProcessingRecipe(menu, inputs, outputs);
        return true;
    }

    public static GenericStack[] buildOutputArray(GTRecipe recipe) {
        return buildOutputs(recipe).toArray(GenericStack[]::new);
    }

    private static List<List<GenericStack>> buildInputs(GTRecipe recipe) {
        var inputs = new ArrayList<List<GenericStack>>();
        appendInputContents(inputs, recipe.inputs);
        appendInputContents(inputs, recipe.tickInputs);
        return inputs;
    }

    private static List<GenericStack> buildOutputs(GTRecipe recipe) {
        var outputs = new ArrayList<GenericStack>();
        appendOutputContents(outputs, recipe.outputs);
        appendOutputContents(outputs, recipe.tickOutputs);
        return outputs;
    }

    private static void appendInputContents(List<List<GenericStack>> target, Map<?, List<Content>> source) {
        if (source == null || source.isEmpty()) {
            return;
        }
        for (var contents : source.values()) {
            for (var content : contents) {
                var options = new ArrayList<GenericStack>();
                addGenericStacks(options, content == null ? null : content.content, true);
                if (!options.isEmpty()) {
                    target.add(List.copyOf(options));
                }
            }
        }
    }

    private static void appendOutputContents(List<GenericStack> target, Map<?, List<Content>> source) {
        if (source == null || source.isEmpty()) {
            return;
        }
        for (var contents : source.values()) {
            for (var content : contents) {
                addGenericStacks(target, content == null ? null : content.content, false);
            }
        }
    }

    private static void addGenericStacks(List<GenericStack> target, Object content, boolean ignoreIntegratedCircuits) {
        if (content == null) {
            return;
        }
        if (content instanceof ItemStack stack) {
            if (!stack.isEmpty() && !(ignoreIntegratedCircuits && IntCircuitBehaviour.isIntegratedCircuit(stack))) {
                target.add(new GenericStack(AEItemKey.of(stack), stack.getCount()));
            }
            return;
        }
        if (content instanceof FluidStack stack) {
            if (!stack.isEmpty()) {
                target.add(new GenericStack(createFluidKey(stack.getFluid(), stack.hasTag() ? stack.getTag().copy() : null),
                        stack.getAmount()));
            }
            return;
        }
        if (content instanceof net.minecraftforge.fluids.FluidStack stack) {
            if (!stack.isEmpty()) {
                target.add(new GenericStack(createFluidKey(stack.getFluid(), stack.hasTag() ? stack.getTag().copy() : null),
                        stack.getAmount()));
            }
            return;
        }
        if (content instanceof Collection<?> collection) {
            for (var element : collection) {
                addGenericStacks(target, element, ignoreIntegratedCircuits);
            }
            return;
        }
        if (content instanceof Object[] array) {
            for (var element : array) {
                addGenericStacks(target, element, ignoreIntegratedCircuits);
            }
            return;
        }
        if (content.getClass().isArray()) {
            int length = Array.getLength(content);
            for (int i = 0; i < length; i++) {
                addGenericStacks(target, Array.get(content, i), ignoreIntegratedCircuits);
            }
        }
    }

    private static AEFluidKey createFluidKey(net.minecraft.world.level.material.Fluid fluid, CompoundTag tag) {
        return tag == null ? AEFluidKey.of(fluid) : AEFluidKey.of(fluid, tag);
    }
}
