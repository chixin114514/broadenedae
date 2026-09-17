package io.github.ydmq.broadenedae.core.universalpattern.reborn.io;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.material.material.Material;
import com.lowdragmc.lowdraglib.gui.editor.ColorPattern;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import io.github.ydmq.broadenedae.core.nbt.FluidStackData;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.SyncedPhantomSlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.NaiveItemTransfer;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRowConversions;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.LazyTextFieldWidget;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

public final class DirectFluidIoComponent implements WildcardIoComponent {
    private static final IGuiTexture GROUP_BG = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.LIGHT_BLUE.color);

    private Fluid fluid;
    private CompoundTag fluidTag;
    private long amount;
    private SyncedPhantomSlotWidget bucketSlot;
    private TextFieldWidget amountEdit;
    private String uiSyncToken = "";

    public DirectFluidIoComponent(@Nullable Fluid fluid, @Nullable CompoundTag fluidTag, long amount) {
        this.fluid = fluid;
        this.fluidTag = fluidTag == null ? null : fluidTag.copy();
        this.amount = Math.max(1L, amount);
    }

    public static DirectFluidIoComponent empty() {
        return new DirectFluidIoComponent(null, null, 1000L);
    }

    @Override
    public String typeId() {
        return "direct_fluid";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        if (this.fluid != null) {
            tag.putString("fluid", BuiltInRegistries.FLUID.getKey(this.fluid).toString());
        }
        if (this.fluidTag != null && !this.fluidTag.isEmpty()) {
            tag.put("tag", this.fluidTag.copy());
        }
        tag.putLong("amount", this.amount);
        return tag;
    }

    public static DirectFluidIoComponent deserialize(CompoundTag tag) {
        Fluid fluid = null;
        if (tag.contains("fluid")) {
            fluid = BuiltInRegistries.FLUID.get(ResourceLocation.parse(tag.getString("fluid")));
        }
        CompoundTag fluidTag = tag.contains("tag") ? tag.getCompound("tag") : null;
        return new DirectFluidIoComponent(fluid, fluidTag, tag.getLong("amount"));
    }

    @Override
    public boolean dependsOnMaterial() {
        return false;
    }

    @Override
    public @Nullable GenericStack apply(Material material) {
        if (this.fluid == null) {
            return null;
        }
        return GenericStack.fromFluidStack(FluidStackData.withExtra(this.fluid, this.amount, this.fluidTag));
    }

    @Override
    public void prepareUiLineSyncToken(String token) {
        this.uiSyncToken = token == null ? "" : token;
    }

    @Override
    public void createUiLine(WidgetGroup group) {
        group.addWidget(new Widget(0, 0, 92, 20).setBackground(GROUP_BG));
        this.bucketSlot = new SyncedPhantomSlotWidget(new NaiveItemTransfer(), 0, 3, 3);
        this.bucketSlot.setSyncToken(this.uiSyncToken);
        if (this.fluid != null) {
            this.bucketSlot.setItemAndSync(makeFluidCarrierStack(this.fluid, this.fluidTag));
        }
        this.amountEdit = new LazyTextFieldWidget(52, 5, 24, 15, () -> Long.toString(this.amount), this::setAmountText);
        this.amountEdit.setNumbersOnly(1, Integer.MAX_VALUE);
        this.amountEdit.setCurrentString(Long.toString(this.amount));
        this.amountEdit.setWheelDur(UniversalPatternConfig.wheelAmountAdjustDuration());
        group.addWidget(this.bucketSlot);
        group.addWidget(new LabelWidget(24, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.fluid_short")));
        group.addWidget(new LabelWidget(44, 7, "mB"));
        group.addWidget(this.amountEdit);
    }

    @Override
    public String draftIdentity() {
        ItemStack currentStack = currentBucketStack();
        if (currentStack.getItem() instanceof BucketItem bucketItem) {
            CompoundTag currentTag = ItemStackData.readOrNull(currentStack);
            if (currentTag != null && currentTag.contains(WildcardRowConversions.CARRIER_FLUID_KEY)) {
                return typeId() + ":fluid=" + currentTag.getString(WildcardRowConversions.CARRIER_FLUID_KEY)
                        + ":tag=" + tagIdentity(currentTag.getCompound(WildcardRowConversions.CARRIER_FLUID_TAG_KEY))
                        + ":amount=" + currentAmountText();
            }
            return typeId() + ":fluid=" + BuiltInRegistries.FLUID.getKey(bucketItem.content)
                    + ":amount=" + currentAmountText();
        }
        if (currentStack.isEmpty()) {
            return typeId() + ":empty:amount=" + currentAmountText();
        }
        return typeId() + ":fluid=" + (this.fluid == null ? "empty" : BuiltInRegistries.FLUID.getKey(this.fluid))
                + ":tag=" + tagIdentity(this.fluidTag) + ":amount=" + currentAmountText();
    }

    private ItemStack currentBucketStack() {
        ItemStack fallback = makeFluidCarrierStack(this.fluid, this.fluidTag);
        if (this.bucketSlot == null || this.bucketSlot.getHandler() == null) {
            return fallback;
        }
        ItemStack stack = this.bucketSlot.getHandler().getItem().copy();
        return stack.isEmpty() ? fallback : stack;
    }

    private String currentAmountText() {
        return this.amountEdit == null ? Long.toString(this.amount) : this.amountEdit.getCurrentString();
    }

    private static String tagIdentity(@Nullable CompoundTag tag) {
        return tag == null || tag.isEmpty() ? "" : Integer.toString(tag.hashCode());
    }

    @Override
    public void onSave() {
        if (this.bucketSlot == null || this.amountEdit == null) {
            return;
        }
        Slot handler = this.bucketSlot.getHandler();
        if (handler != null) {
            ItemStack stack = handler.getItem();
            if (stack.getItem() instanceof BucketItem bucketItem) {
                CompoundTag stackTag = ItemStackData.readOrNull(stack);
                if (stackTag != null && stackTag.contains(WildcardRowConversions.CARRIER_FLUID_KEY)) {
                    this.fluid = BuiltInRegistries.FLUID.get(ResourceLocation.parse(stackTag.getString(WildcardRowConversions.CARRIER_FLUID_KEY)));
                    this.fluidTag = stackTag.contains(WildcardRowConversions.CARRIER_FLUID_TAG_KEY)
                            ? stackTag.getCompound(WildcardRowConversions.CARRIER_FLUID_TAG_KEY).copy()
                            : null;
                } else {
                    this.fluid = bucketItem.content;
                    this.fluidTag = null;
                }
            }
        }
        setAmountText(this.amountEdit.getCurrentString());
    }

    private void setAmountText(String raw) {
        try {
            this.amount = Math.max(1L, Long.parseLong(raw));
        } catch (NumberFormatException ignored) {
            this.amount = 1000L;
        }
    }

    public @Nullable Fluid fluid() {
        return this.fluid;
    }

    public static ItemStack makeFluidCarrierStack(@Nullable Fluid fluid, @Nullable CompoundTag fluidTag) {
        if (fluid == null) {
            return ItemStack.EMPTY;
        }
        net.minecraft.world.item.Item bucketItem = fluid.getBucket();
        if (bucketItem != net.minecraft.world.item.Items.AIR) {
            ItemStack stack = new ItemStack(bucketItem);
            if (fluidTag != null && !fluidTag.isEmpty()) {
                ItemStackData.write(stack, fluidTag.copy());
            }
            return stack;
        }
        ItemStack carrier = new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET);
        CompoundTag tag = ItemStackData.read(carrier);
        tag.putString(WildcardRowConversions.CARRIER_FLUID_KEY, BuiltInRegistries.FLUID.getKey(fluid).toString());
        if (fluidTag != null && !fluidTag.isEmpty()) {
            tag.put(WildcardRowConversions.CARRIER_FLUID_TAG_KEY, fluidTag.copy());
        }
        ItemStackData.write(carrier, tag);
        return carrier;
    }
}
