package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import com.lowdragmc.lowdraglib.side.item.IItemTransfer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public final class NaiveItemTransfer implements IItemTransfer {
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
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate, boolean notifyChanges) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!simulate) {
            this.stack = stack.copy();
            if (notifyChanges) {
                onContentsChanged();
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    @NotNull
    public ItemStack extractItem(int slot, int amount, boolean simulate, boolean notifyChanges) {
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
            if (notifyChanges) {
                onContentsChanged();
            }
        }
        return extracted;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return true;
    }

    @Override
    @NotNull
    public Object createSnapshot() {
        return this.stack.copy();
    }

    @Override
    public void restoreFromSnapshot(Object snapshot) {
        if (snapshot instanceof ItemStack itemStack) {
            this.stack = itemStack.copy();
        }
    }
}
