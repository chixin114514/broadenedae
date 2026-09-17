package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public final class NaiveItemTransfer implements IItemHandlerModifiable {
    private ItemStack stack = ItemStack.EMPTY;

    @Override
    public int getSlots() {
        return 1;
    }

    @Override
    @NotNull
    public ItemStack getStackInSlot(int slot) {
        return this.stack;
    }

    @Override
    @NotNull
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!simulate) {
            setStackInSlot(slot, stack);
        }
        return ItemStack.EMPTY;
    }

    @Override
    @NotNull
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0 || this.stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted = this.stack.copy();
        extracted.setCount(Math.min(amount, this.stack.getCount()));
        if (!simulate) {
            this.stack.shrink(extracted.getCount());
            if (this.stack.isEmpty()) {
                this.stack = ItemStack.EMPTY;
            }
        }
        return extracted;
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        this.stack = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return true;
    }
}
