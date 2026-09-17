package io.github.ydmq.broadenedae.core.universalpattern.reborn.io;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.material.material.Material;
import com.lowdragmc.lowdraglib.gui.editor.ColorPattern;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.SyncedPhantomSlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.NaiveItemTransfer;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.LazyTextFieldWidget;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class DirectItemIoComponent implements WildcardIoComponent {
    private static final IGuiTexture GROUP_BG = ResourceBorderTexture.BUTTON_COMMON.copy().setColor(ColorPattern.CYAN.color);

    private ItemStack template;
    private long amount;
    private SyncedPhantomSlotWidget itemSlot;
    private TextFieldWidget amountEdit;
    private String uiSyncToken = "";

    public DirectItemIoComponent(ItemStack template, long amount) {
        this.template = template.isEmpty() ? ItemStack.EMPTY : template.copyWithCount(1);
        this.amount = Math.max(1L, amount);
    }

    public static DirectItemIoComponent empty() {
        return new DirectItemIoComponent(ItemStack.EMPTY, 1L);
    }

    @Override
    public String typeId() {
        return "direct_item";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        // 1.20 wrote the (possibly empty) stack here; ItemStackData.saveStack keeps that shape (an empty
        // stack encodes to {} and parses back to ItemStack.EMPTY, like 1.20's air/Count:0 pair).
        tag.put("item", ItemStackData.saveStack(this.template));
        tag.putLong("amount", this.amount);
        return tag;
    }

    public static DirectItemIoComponent deserialize(CompoundTag tag) {
        return new DirectItemIoComponent(ItemStackData.parseStack(tag.getCompound("item")), tag.getLong("amount"));
    }

    @Override
    public boolean dependsOnMaterial() {
        return false;
    }

    @Override
    public @Nullable GenericStack apply(Material material) {
        if (this.template.isEmpty()) {
            return null;
        }
        ItemStack stack = this.template.copy();
        stack.setCount((int) Math.min(Integer.MAX_VALUE, Math.max(1L, this.amount)));
        return GenericStack.fromItemStack(stack);
    }

    @Override
    public void prepareUiLineSyncToken(String token) {
        this.uiSyncToken = token == null ? "" : token;
    }

    @Override
    public void createUiLine(WidgetGroup group) {
        group.addWidget(new Widget(0, 0, 92, 20).setBackground(GROUP_BG));
        this.itemSlot = new SyncedPhantomSlotWidget(new NaiveItemTransfer(), 0, 3, 3);
        this.itemSlot.setSyncToken(this.uiSyncToken);
        Slot handler = this.itemSlot.getHandler();
        if (handler != null) {
            handler.set(this.template.copy());
        }
        this.amountEdit = new LazyTextFieldWidget(52, 5, 24, 15, () -> Long.toString(this.amount), this::setAmountText);
        this.amountEdit.setNumbersOnly(1, Integer.MAX_VALUE);
        this.amountEdit.setCurrentString(Long.toString(this.amount));
        this.amountEdit.setWheelDur(UniversalPatternConfig.wheelAmountAdjustDuration());
        group.addWidget(this.itemSlot);
        group.addWidget(new LabelWidget(24, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.item_short")));
        group.addWidget(new LabelWidget(44, 7, "x"));
        group.addWidget(this.amountEdit);
    }

    @Override
    public String draftIdentity() {
        return typeId() + ":item=" + stackIdentity(currentSlotStack()) + ":amount=" + currentAmountText();
    }

    private ItemStack currentSlotStack() {
        if (this.itemSlot == null || this.itemSlot.getHandler() == null) {
            return this.template.copy();
        }
        ItemStack stack = this.itemSlot.getHandler().getItem().copy();
        return stack.isEmpty() ? this.template.copy() : stack;
    }

    private String currentAmountText() {
        return this.amountEdit == null ? Long.toString(this.amount) : this.amountEdit.getCurrentString();
    }

    private static String stackIdentity(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }
        StringBuilder builder = new StringBuilder(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (ItemStackData.has(stack)) {
            builder.append('#').append(ItemStackData.read(stack).hashCode());
        }
        return builder.toString();
    }

    @Override
    public void onSave() {
        if (this.itemSlot == null || this.amountEdit == null) {
            return;
        }
        Slot handler = this.itemSlot.getHandler();
        if (handler != null) {
            ItemStack stack = handler.getItem().copy();
            if (!stack.isEmpty()) {
                stack.setCount(1);
                this.template = stack;
            }
        }
        setAmountText(this.amountEdit.getCurrentString());
    }

    private void setAmountText(String raw) {
        try {
            this.amount = Math.max(1L, Long.parseLong(raw));
        } catch (NumberFormatException ignored) {
            this.amount = 1L;
        }
    }

    public ItemStack template() {
        return this.template.copy();
    }

    public long amount() {
        return this.amount;
    }
}
