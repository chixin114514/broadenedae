package io.github.ydmq.broadenedae.core.universalpattern.reborn.io;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.lowdragmc.lowdraglib.misc.FluidStorage;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.PhantomFluidWidget;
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
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public final class AutoDirectIoComponent implements WildcardIoComponent {
    private static final IGuiTexture GROUP_BG = ResourceBorderTexture.BUTTON_COMMON.copy().setColor(0xFF476A69);

    private ItemStack template;
    private Fluid fluid;
    private CompoundTag fluidTag;
    private long amount;
    private SyncedPhantomSlotWidget slotWidget;
    private PhantomFluidWidget fluidWidget;
    private TextFieldWidget amountEdit;
    private String uiSyncToken = "";

    public AutoDirectIoComponent(ItemStack template, @Nullable Fluid fluid, @Nullable CompoundTag fluidTag, long amount) {
        this.template = template.isEmpty() ? ItemStack.EMPTY : template.copyWithCount(1);
        this.fluid = fluid;
        this.fluidTag = fluidTag == null ? null : fluidTag.copy();
        this.amount = Math.max(1L, amount);
    }

    public static AutoDirectIoComponent empty() {
        return new AutoDirectIoComponent(ItemStack.EMPTY, null, null, 1L);
    }

    public static AutoDirectIoComponent deserialize(CompoundTag tag) {
        ItemStack stack = tag.contains("item") ? ItemStack.of(tag.getCompound("item")) : ItemStack.EMPTY;
        Fluid fluid = null;
        if (tag.contains("fluid")) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("fluid"));
            fluid = id == null ? null : BuiltInRegistries.FLUID.get(id);
        }
        CompoundTag fluidTag = tag.contains("tag") ? tag.getCompound("tag") : null;
        return new AutoDirectIoComponent(stack, fluid, fluidTag, tag.getLong("amount"));
    }

    @Override
    public String typeId() {
        return "direct_io";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        if (!this.template.isEmpty()) {
            tag.put("item", this.template.save(new CompoundTag()));
        }
        if (this.fluid != null) {
            tag.putString("fluid", BuiltInRegistries.FLUID.getKey(this.fluid).toString());
        }
        if (this.fluidTag != null && !this.fluidTag.isEmpty()) {
            tag.put("tag", this.fluidTag.copy());
        }
        tag.putLong("amount", this.amount);
        return tag;
    }

    @Override
    public boolean dependsOnMaterial() {
        return false;
    }

    @Override
    public @Nullable GenericStack apply(Material material) {
        if (!this.template.isEmpty()) {
            ItemStack stack = this.template.copy();
            stack.setCount((int) Math.min(Integer.MAX_VALUE, Math.max(1L, this.amount)));
            return GenericStack.fromItemStack(stack);
        }
        if (this.fluid != null) {
            return GenericStack.fromFluidStack(new FluidStack(this.fluid,
                    (int) Math.min(Integer.MAX_VALUE, this.amount),
                    this.fluidTag == null ? null : this.fluidTag.copy()));
        }
        return null;
    }

    @Override
    public void prepareUiLineSyncToken(String token) {
        this.uiSyncToken = token == null ? "" : token;
    }

    @Override
    public void createUiLine(WidgetGroup group) {
        int lineWidth = Math.max(88, group.getSizeWidth());
        group.addWidget(new Widget(0, 0, lineWidth, 20).setBackground(GROUP_BG));
        FluidStorage ghostFluidStorage = new FluidStorage(Integer.MAX_VALUE);
        this.fluidWidget = new PhantomFluidWidget(ghostFluidStorage, 0, 3, 2, 18, 18,
                this::currentGhostFluid, this::acceptGhostFluid);
        this.fluidWidget.setAllowClickFilled(false);
        this.fluidWidget.setAllowClickDrained(false);
        this.fluidWidget.setClientSideWidget();
        this.slotWidget = new SyncedPhantomSlotWidget(new NaiveItemTransfer(), 0, 3, 2);
        this.slotWidget.setSyncToken(this.uiSyncToken);
        // server-side authoritative fluid update: the client-only PhantomFluidWidget cannot reach the server,
        // so we install a syncFluidToServer receiver here. Without this, dragging a fluid into the GUI updates
        // only the client copy of the component fields, leaving server-side onSave() to serialise an empty fluid.
        this.slotWidget.setFluidSyncReceiver((stack, amount) -> {
            if (stack == null || stack.isEmpty()) {
                this.fluid = null;
                this.fluidTag = null;
                return;
            }
            this.template = ItemStack.EMPTY;
            this.fluid = stack.getFluid();
            this.fluidTag = stack.hasTag() ? stack.getTag().copy() : null;
            if (amount > 0L) {
                this.amount = amount;
            }
        });
        if (!this.template.isEmpty()) {
            this.slotWidget.setItemAndSync(this.template.copy());
        } else if (this.fluid != null) {
            this.slotWidget.setItemAndSync(DirectFluidIoComponent.makeFluidCarrierStack(this.fluid, this.fluidTag));
        }
        this.amountEdit = new LazyTextFieldWidget(96, 4, 28, 15, () -> Long.toString(this.amount), this::setAmountText);
        this.amountEdit.setNumbersOnly(1, Integer.MAX_VALUE);
        this.amountEdit.setCurrentString(Long.toString(this.amount));
        this.amountEdit.setWheelDur(UniversalPatternConfig.wheelAmountAdjustDuration());
        group.addWidget(this.fluidWidget);
        group.addWidget(this.slotWidget);
        group.addWidget(new ImageWidget(24, 2, 62, 16,
                () -> new TextTexture(shorten(currentKindLabel(), 12)).setDropShadow(false)));
        group.addWidget(new ImageWidget(88, 2, 8, 16, () -> new TextTexture("x").setDropShadow(false)));
        group.addWidget(this.amountEdit);
    }

    @Override
    public String draftIdentity() {
        ItemStack currentStack = currentSlotStack();
        String amountText = currentAmountText();
        if (currentStack.getItem() instanceof BucketItem bucketItem) {
            if (currentStack.hasTag() && currentStack.getTag().contains(WildcardRowConversions.CARRIER_FLUID_KEY)) {
                return typeId() + ":fluid=" + currentStack.getTag().getString(WildcardRowConversions.CARRIER_FLUID_KEY)
                        + ":amount=" + amountText;
            }
            return typeId() + ":fluid=" + BuiltInRegistries.FLUID.getKey(bucketItem.getFluid())
                    + ":amount=" + amountText;
        }
        if (!currentStack.isEmpty()) {
            return typeId() + ":item=" + stackIdentity(currentStack) + ":amount=" + amountText;
        }
        if (this.fluid != null) {
            return typeId() + ":fluid=" + BuiltInRegistries.FLUID.getKey(this.fluid)
                    + ":tag=" + tagIdentity(this.fluidTag) + ":amount=" + amountText;
        }
        return typeId() + ":empty:amount=" + amountText;
    }

    private ItemStack currentSlotStack() {
        if (this.slotWidget == null || this.slotWidget.getHandler() == null) {
            return fallbackDisplayStack();
        }
        ItemStack stack = this.slotWidget.getHandler().getItem().copy();
        return stack.isEmpty() ? fallbackDisplayStack() : stack;
    }

    private ItemStack fallbackDisplayStack() {
        if (!this.template.isEmpty()) {
            return this.template.copy();
        }
        if (this.fluid != null) {
            return DirectFluidIoComponent.makeFluidCarrierStack(this.fluid, this.fluidTag);
        }
        return ItemStack.EMPTY;
    }

    private String currentAmountText() {
        return this.amountEdit == null ? Long.toString(this.amount) : this.amountEdit.getCurrentString();
    }

    private static String stackIdentity(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }
        StringBuilder builder = new StringBuilder(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (stack.hasTag()) {
            builder.append('#').append(stack.getTag().hashCode());
        }
        return builder.toString();
    }

    private static String tagIdentity(@Nullable CompoundTag tag) {
        return tag == null || tag.isEmpty() ? "" : Integer.toString(tag.hashCode());
    }

    @Override
    public void onSave() {
        if (this.slotWidget == null || this.amountEdit == null) {
            return;
        }
        Slot handler = this.slotWidget.getHandler();
        if (handler != null) {
            ItemStack stack = handler.getItem().copy();
            if (stack.getItem() instanceof BucketItem bucketItem) {
                this.template = ItemStack.EMPTY;
                if (stack.hasTag() && stack.getTag().contains(WildcardRowConversions.CARRIER_FLUID_KEY)) {
                    this.fluid = BuiltInRegistries.FLUID.get(new ResourceLocation(stack.getTag().getString(WildcardRowConversions.CARRIER_FLUID_KEY)));
                    this.fluidTag = stack.getTag().contains(WildcardRowConversions.CARRIER_FLUID_TAG_KEY)
                            ? stack.getTag().getCompound(WildcardRowConversions.CARRIER_FLUID_TAG_KEY).copy()
                            : null;
                } else {
                    this.fluid = bucketItem.getFluid();
                    this.fluidTag = null;
                }
            } else if (!stack.isEmpty()) {
                stack.setCount(1);
                this.template = stack;
                this.fluid = null;
                this.fluidTag = null;
            }
            // Empty slot: keep persisted fields. The fluid path is also kept up to date by the
            // SyncedPhantomSlotWidget#setFluidSyncReceiver hook installed in createUiLine, so even when the
            // server slot lags behind a fluid drop the component's own fluid/fluidTag are still authoritative.
        }
        setAmountText(this.amountEdit.getCurrentString());
    }

    private com.lowdragmc.lowdraglib.side.fluid.FluidStack currentGhostFluid() {
        if (this.fluid == null) {
            return com.lowdragmc.lowdraglib.side.fluid.FluidStack.empty();
        }
        return com.lowdragmc.lowdraglib.side.fluid.FluidStack.create(this.fluid, this.amount,
                this.fluidTag == null ? null : this.fluidTag.copy());
    }

    private void acceptGhostFluid(com.lowdragmc.lowdraglib.side.fluid.FluidStack ghost) {
        if (ghost == null || ghost.isEmpty()) {
            return;
        }
        this.template = ItemStack.EMPTY;
        this.fluid = ghost.getFluid();
        this.fluidTag = ghost.hasTag() ? ghost.getTag().copy() : null;
        syncSlotDisplay();
        // syncSlotDisplay() pushes a carrier-bucket ItemStack to the server slot, but server-side onSave() also
        // needs the authoritative Fluid identity even if the carrier-bucket decoding path is fragile (e.g. mods
        // that intercept BucketItem). Send the fluid explicitly through the SyncedPhantomSlotWidget channel.
        if (this.slotWidget != null) {
            this.slotWidget.syncFluidToServer(this.fluid, this.fluidTag, this.amount);
        }
    }

    private void syncSlotDisplay() {
        if (this.slotWidget == null) {
            return;
        }
        if (!this.template.isEmpty()) {
            this.slotWidget.setItemAndSync(this.template.copy());
            return;
        }
        if (this.fluid != null) {
            this.slotWidget.setItemAndSync(DirectFluidIoComponent.makeFluidCarrierStack(this.fluid, this.fluidTag));
            return;
        }
        this.slotWidget.setItemAndSync(ItemStack.EMPTY);
    }

    private String currentKindLabel() {
        if (!this.template.isEmpty()) {
            return this.template.getHoverName().getString();
        }
        if (this.fluid != null) {
            return new FluidStack(this.fluid, 1, this.fluidTag == null ? null : this.fluidTag.copy())
                    .getDisplayName()
                    .getString();
        }
        return WildcardTexts.tr("wildcard_pattern_reborn.ui.single");
    }

    private void setAmountText(String raw) {
        try {
            this.amount = Math.max(1L, Long.parseLong(raw));
        } catch (NumberFormatException ignored) {
            this.amount = 1L;
        }
    }

    private static String shorten(String text, int maxChars) {
        if (text == null || text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, Math.max(0, maxChars - 3)) + "...";
    }

    public ItemStack template() {
        return this.template.copy();
    }

    public @Nullable Fluid fluid() {
        return this.fluid;
    }

    public long amount() {
        return this.amount;
    }
}
