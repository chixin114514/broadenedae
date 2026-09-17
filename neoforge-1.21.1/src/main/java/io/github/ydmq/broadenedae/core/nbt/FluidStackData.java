package io.github.ydmq.broadenedae.core.nbt;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Fluid equivalent of {@link ItemStackData}: Minecraft 1.21 replaced {@code FluidStack}'s raw NBT
 * with data components, while this mod's persisted schema still stores that extra data as a
 * {@link CompoundTag} (see {@code broadenedae.carrier_fluid_tag} and the {@code "tag"} keys in the
 * wildcard I/O components).
 *
 * <p>The encoding is a plain {@link DataComponentPatch} codec round-trip, so the NBT written into
 * our schema is stable and self-consistent; nothing else may invent a different representation.
 */
public final class FluidStackData {
    private FluidStackData() {
    }

    /** Encodes a fluid stack's extra component data as NBT; {@code null} when it carries none. */
    public static CompoundTag extraTag(FluidStack stack) {
        return stack == null ? null : extraTag(stack.getComponentsPatch());
    }

    /** Encodes a component patch as NBT; {@code null} when it is empty. */
    public static CompoundTag extraTag(DataComponentPatch patch) {
        if (patch == null || patch.isEmpty()) {
            return null;
        }
        return DataComponentPatch.CODEC.encodeStart(RegistryAwareNbt.ops(), patch)
                .result()
                .filter(tag -> tag instanceof CompoundTag)
                .map(tag -> ((CompoundTag) tag).copy())
                .orElse(null);
    }

    /** Rebuilds a fluid stack, reapplying component data previously produced by {@link #extraTag(FluidStack)}. */
    public static FluidStack withExtra(Fluid fluid, long amount, CompoundTag extra) {
        FluidStack stack = new FluidStack(fluid,
                (int) Math.min(Integer.MAX_VALUE, Math.max(1L, amount)));
        applyExtra(stack, extra);
        return stack;
    }

    /** Reapplies component data previously produced by {@link #extraTag(FluidStack)} onto a stack in place. */
    public static void applyExtra(FluidStack stack, CompoundTag extra) {
        if (stack == null || extra == null || extra.isEmpty()) {
            return;
        }
        DataComponentPatch.CODEC.parse(RegistryAwareNbt.ops(), extra)
                .result()
                .ifPresent(stack::applyComponents);
    }
}
