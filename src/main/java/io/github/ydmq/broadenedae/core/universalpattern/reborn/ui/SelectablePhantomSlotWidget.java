package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import com.lowdragmc.lowdraglib.side.item.IItemTransfer;
import java.util.function.IntConsumer;

public class SelectablePhantomSlotWidget extends SyncedPhantomSlotWidget {
    private final int selectionIndex;
    private final IntConsumer onSelect;

    public SelectablePhantomSlotWidget(IItemTransfer itemTransfer, int slotIndex, int x, int y, int selectionIndex,
            IntConsumer onSelect) {
        super(itemTransfer, slotIndex, x, y);
        this.selectionIndex = selectionIndex;
        this.onSelect = onSelect;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (isMouseOverElement(mouseX, mouseY)) {
            this.onSelect.accept(this.selectionIndex);
            return true;
        }
        return handled;
    }
}
