package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoDirectIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoTagIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectFluidIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.DirectItemIoComponent;

/**
 * Converts a live processing row between its "single item/fluid" form ({@link AutoDirectIoComponent})
 * and its "category" form ({@link AutoTagIoComponent}), preserving the representative content and amount.
 * Legacy single-form rows from old NBT ({@link DirectItemIoComponent}, {@link DirectFluidIoComponent})
 * convert one-way into the live category form; prefix/fluid-key legacy rows carry no sample and stay
 * unconvertible (null).
 */
public final class WildcardRowConversions {
    public static final String CARRIER_FLUID_KEY = "broadenedae.carrier_fluid";
    public static final String CARRIER_FLUID_TAG_KEY = "broadenedae.carrier_fluid_tag";

    private WildcardRowConversions() {
    }

    /**
     * @return the converted row, or null when the row type has no defined conversion.
     */
    public static @Nullable WildcardIoComponent convert(WildcardIoComponent component) {
        if (component instanceof AutoTagIoComponent tagRow) {
            return toSingle(tagRow);
        }
        if (component instanceof AutoDirectIoComponent directRow) {
            if (directRow.fluid() != null) {
                return fluidToCategory(directRow.fluid(), fluidTagOf(directRow.serialize()), directRow.amount());
            }
            return itemToCategory(directRow.template(), directRow.amount());
        }
        if (component instanceof DirectItemIoComponent legacyItem) {
            return itemToCategory(legacyItem.template(), legacyItem.amount());
        }
        if (component instanceof DirectFluidIoComponent legacyFluid) {
            CompoundTag serialized = legacyFluid.serialize();
            long amount = Math.max(1L, serialized.getLong("amount"));
            if (legacyFluid.fluid() == null) {
                return new AutoTagIoComponent(ItemStack.EMPTY, WildcardPatternTag.EMPTY, amount);
            }
            return fluidToCategory(legacyFluid.fluid(), fluidTagOf(serialized), amount);
        }
        return null;
    }

    private static AutoDirectIoComponent toSingle(AutoTagIoComponent row) {
        ItemStack sample = row.sample();
        if (sample.isEmpty()) {
            return new AutoDirectIoComponent(ItemStack.EMPTY, null, null, row.amount());
        }
        CompoundTag sampleTag = ItemStackData.readOrNull(sample);
        if (sampleTag != null && sampleTag.contains(CARRIER_FLUID_KEY)) {
            // Mirrors AutoDirectIoComponent.onSave()'s carrier-bucket parsing.
            ResourceLocation fluidId = ResourceLocation.tryParse(sampleTag.getString(CARRIER_FLUID_KEY));
            Fluid fluid = fluidId == null ? null : BuiltInRegistries.FLUID.get(fluidId);
            if (fluid == null || fluid == Fluids.EMPTY) {
                return new AutoDirectIoComponent(ItemStack.EMPTY, null, null, row.amount());
            }
            CompoundTag fluidTag = sampleTag.contains(CARRIER_FLUID_TAG_KEY)
                    ? sampleTag.getCompound(CARRIER_FLUID_TAG_KEY).copy()
                    : null;
            return new AutoDirectIoComponent(ItemStack.EMPTY, fluid, fluidTag, row.amount());
        }
        if (sample.getItem() instanceof BucketItem bucketItem && bucketItem.content != Fluids.EMPTY) {
            return new AutoDirectIoComponent(ItemStack.EMPTY, bucketItem.content, null, row.amount());
        }
        return new AutoDirectIoComponent(sample.copyWithCount(1), null, null, row.amount());
    }

    private static AutoTagIoComponent itemToCategory(ItemStack template, long amount) {
        if (template.isEmpty()) {
            return new AutoTagIoComponent(ItemStack.EMPTY, WildcardPatternTag.EMPTY, amount);
        }
        return new AutoTagIoComponent(template.copyWithCount(1),
                WildcardPatternTag.fromItem(template.getItem()), amount);
    }

    private static AutoTagIoComponent fluidToCategory(Fluid fluid, @Nullable CompoundTag fluidTag, long amount) {
        ItemStack bucketStack = new ItemStack(fluid.getBucket());
        WildcardPatternTag tag = bucketStack.isEmpty()
                ? WildcardPatternTag.exactFluid(fluid)
                : WildcardPatternTag.fromItem(bucketStack.getItem());
        ItemStack sample = bucketStack.isEmpty()
                ? DirectFluidIoComponent.makeFluidCarrierStack(fluid, fluidTag)
                : bucketStack;
        return new AutoTagIoComponent(sample, tag, amount);
    }

    private static @Nullable CompoundTag fluidTagOf(CompoundTag serialized) {
        return serialized.contains("tag") ? serialized.getCompound("tag") : null;
    }
}
