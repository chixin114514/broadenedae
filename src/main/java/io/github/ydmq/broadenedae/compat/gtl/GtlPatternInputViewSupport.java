package io.github.ydmq.broadenedae.compat.gtl;

import com.google.common.primitives.Ints;
import com.gregtechceu.gtceu.utils.FluidStackHashStrategy;
import com.gregtechceu.gtceu.utils.ItemStackHashStrategy;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;

import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import net.minecraft.world.item.ItemStack;

public final class GtlPatternInputViewSupport {
    /**
     * Keep one-shot AE dispatch, but bound the amount exposed to GTL's parallel
     * solver so it doesn't try to evaluate billions of operations from one slot.
     * This matches GTL's dedicated ME parallel core ceiling.
     */
    public static final long MAX_VISIBLE_PARALLEL_INPUT_AMOUNT = 4_194_304L;

    private GtlPatternInputViewSupport() {
    }

    public static Object2LongMap<ItemStack> clampItemStackMap(Object2LongMap<ItemStack> source) {
        var clamped = new Object2LongOpenCustomHashMap<ItemStack>(ItemStackHashStrategy.comparingAllButCount());
        if (source == null || source.isEmpty()) {
            return clamped;
        }

        for (var entry : Object2LongMaps.fastIterable(source)) {
            long amount = Math.min(entry.getLongValue(), MAX_VISIBLE_PARALLEL_INPUT_AMOUNT);
            if (amount > 0L) {
                clamped.addTo(entry.getKey(), amount);
            }
        }
        return clamped;
    }

    public static Object2LongMap<FluidStack> clampFluidStackMap(Object2LongMap<FluidStack> source) {
        var clamped = new Object2LongOpenCustomHashMap<FluidStack>(FluidStackHashStrategy.comparingAllButAmount());
        if (source == null || source.isEmpty()) {
            return clamped;
        }

        for (var entry : Object2LongMaps.fastIterable(source)) {
            long amount = Math.min(entry.getLongValue(), MAX_VISIBLE_PARALLEL_INPUT_AMOUNT);
            if (amount > 0L) {
                clamped.addTo(entry.getKey(), amount);
            }
        }
        return clamped;
    }

    public static ObjectList<ItemStack> clampItemStackList(ObjectList<ItemStack> source) {
        var clamped = new ObjectArrayList<ItemStack>(source == null ? 0 : source.size());
        if (source == null || source.isEmpty()) {
            return clamped;
        }

        for (var stack : source) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            var copy = stack.copy();
            copy.setCount(Ints.saturatedCast(Math.min(stack.getCount(), MAX_VISIBLE_PARALLEL_INPUT_AMOUNT)));
            clamped.add(copy);
        }
        return clamped;
    }

    public static ObjectList<FluidStack> clampFluidStackList(ObjectList<FluidStack> source) {
        var clamped = new ObjectArrayList<FluidStack>(source == null ? 0 : source.size());
        if (source == null || source.isEmpty()) {
            return clamped;
        }

        for (var stack : source) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            clamped.add(FluidStack.create(stack.getFluid(), Math.min(stack.getAmount(), MAX_VISIBLE_PARALLEL_INPUT_AMOUNT),
                    stack.getTag()));
        }
        return clamped;
    }

    public static Int2ObjectMap<java.util.List<ItemStack>> clampItemSlotContents(
            Int2ObjectMap<java.util.List<ItemStack>> source) {
        var clamped = new Int2ObjectArrayMap<java.util.List<ItemStack>>();
        if (source == null || source.isEmpty()) {
            return clamped;
        }

        for (var entry : source.int2ObjectEntrySet()) {
            var list = new ObjectArrayList<ItemStack>(entry.getValue().size());
            for (var stack : entry.getValue()) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                var copy = stack.copy();
                copy.setCount(Ints.saturatedCast(Math.min(stack.getCount(), MAX_VISIBLE_PARALLEL_INPUT_AMOUNT)));
                list.add(copy);
            }
            clamped.put(entry.getIntKey(), list);
        }
        return clamped;
    }

    public static Int2ObjectMap<java.util.List<FluidStack>> clampFluidSlotContents(
            Int2ObjectMap<java.util.List<FluidStack>> source) {
        var clamped = new Int2ObjectArrayMap<java.util.List<FluidStack>>();
        if (source == null || source.isEmpty()) {
            return clamped;
        }

        for (var entry : source.int2ObjectEntrySet()) {
            var list = new ObjectArrayList<FluidStack>(entry.getValue().size());
            for (var stack : entry.getValue()) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                list.add(FluidStack.create(stack.getFluid(),
                        Math.min(stack.getAmount(), MAX_VISIBLE_PARALLEL_INPUT_AMOUNT), stack.getTag()));
            }
            clamped.put(entry.getIntKey(), list);
        }
        return clamped;
    }
}
