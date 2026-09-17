package io.github.ydmq.broadenedae.core.universalpattern.reborn.io;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.material.material.Material;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget;
import com.lowdragmc.lowdraglib.gui.widget.PhantomFluidWidget;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.nbt.FluidStackData;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.NaiveItemTransfer;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardRowConversions;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternTag;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.LazyTextFieldWidget;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.SyncedPhantomSlotWidget;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public final class AutoTagIoComponent implements WildcardIoComponent {
    private static final IGuiTexture GROUP_BG = ResourceBorderTexture.BUTTON_COMMON.copy().setColor(0xFF59477B);

    private ItemStack sample;
    private WildcardPatternTag tag;
    private long amount;
    private SyncedPhantomSlotWidget slotWidget;
    private PhantomFluidWidget fluidWidget;
    private TextFieldWidget amountEdit;
    private String uiSyncToken = "";

    public AutoTagIoComponent(ItemStack sample, @Nullable WildcardPatternTag tag, long amount) {
        this.sample = sample.isEmpty() ? ItemStack.EMPTY : sample.copyWithCount(1);
        this.tag = tag == null ? WildcardPatternTag.EMPTY : tag;
        this.amount = Math.max(1L, amount);
    }

    public static AutoTagIoComponent empty() {
        return new AutoTagIoComponent(ItemStack.EMPTY, WildcardPatternTag.EMPTY, 1L);
    }

    public static AutoTagIoComponent deserialize(CompoundTag tag) {
        ItemStack sample = tag.contains("sample") ? ItemStackData.parseStack(tag.getCompound("sample")) : ItemStack.EMPTY;
        WildcardPatternTag wildcardTag = tag.contains("wildcard") ? WildcardPatternTag.fromTag(tag.getCompound("wildcard"))
                : sample.isEmpty() ? WildcardPatternTag.EMPTY : WildcardPatternTag.fromItem(sample.getItem());
        return new AutoTagIoComponent(sample, wildcardTag, tag.getLong("amount"));
    }

    @Override
    public String typeId() {
        return "tag_io";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        if (!this.sample.isEmpty()) {
            tag.put("sample", ItemStackData.saveStack(this.sample));
        }
        tag.put("wildcard", this.tag.toTag());
        tag.putLong("amount", this.amount);
        return tag;
    }

    @Override
    public boolean dependsOnMaterial() {
        return this.tag.dependsOnMaterial();
    }

    @Override
    public boolean dependsOnRecipe() {
        return this.tag.dependsOnRecipe();
    }

    @Override
    public @Nullable GenericStack apply(Material material) {
        return this.tag.toGenericStack(material, this.amount);
    }

    @Override
    public void prepareUiLineSyncToken(String token) {
        this.uiSyncToken = token == null ? "" : token;
    }

    @Override
    public void createUiLine(WidgetGroup group) {
        int lineWidth = Math.max(88, group.getSizeWidth());
        group.addWidget(new Widget(0, 0, lineWidth, 20).setBackground(GROUP_BG));
        // Storage is constructed inline because the component itself never reads it back; PhantomFluidWidget
        // owns the lifetime once handed over.
        FluidTank ghostFluidStorage = new FluidTank(Integer.MAX_VALUE);
        this.fluidWidget = new PhantomFluidWidget(ghostFluidStorage, 0, 3, 2, 18, 18,
                this::currentGhostFluid, this::acceptGhostFluid);
        this.fluidWidget.setAllowClickFilled(false);
        this.fluidWidget.setAllowClickDrained(false);
        this.fluidWidget.setClientSideWidget();
        this.slotWidget = new SyncedPhantomSlotWidget(new NaiveItemTransfer(), 0, 3, 2);
        this.slotWidget.setSyncToken(this.uiSyncToken);
        // server-authoritative fluid sync: PhantomFluidWidget runs only on the client, so dragging a fluid in
        // never updates server-side this.sample/this.tag without an explicit channel. Install a fluid receiver
        // that reproduces acceptGhostFluid()'s effect on the server.
        this.slotWidget.setFluidSyncReceiver((stack, amount) -> {
            if (stack == null || stack.isEmpty()) {
                this.tag = WildcardPatternTag.fluid(null);
                return;
            }
            ItemStack bucket = DirectFluidIoComponent.makeFluidCarrierStack(stack.getFluid(),
                    FluidStackData.extraTag(stack));
            this.sample = bucket.isEmpty() ? ItemStack.EMPTY : bucket;
            if (!bucket.isEmpty()) {
                CompoundTag bucketTag = ItemStackData.readOrNull(bucket);
                if (bucketTag != null && bucketTag.contains(WildcardRowConversions.CARRIER_FLUID_KEY)) {
                    this.tag = WildcardPatternTag.exactFluid(stack.getFluid());
                } else {
                    this.tag = WildcardPatternTag.fromItem(bucket.getItem());
                }
            } else {
                this.tag = WildcardPatternTag.fluid(null);
            }
            if (amount > 0L) {
                this.amount = amount;
            }
        });
        Slot handler = this.slotWidget.getHandler();
        if (handler != null && !this.sample.isEmpty()) {
            handler.set(this.sample.copy());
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
        String sampleIdentity = currentStack.isEmpty() ? stackIdentity(this.sample) : stackIdentity(currentStack);
        String tagIdentity = currentStack.isEmpty() ? wildcardTagIdentity(this.tag) : sampleIdentity;
        return typeId() + ":sample=" + sampleIdentity + ":tag=" + tagIdentity + ":amount=" + currentAmountText();
    }

    private ItemStack currentSlotStack() {
        if (this.slotWidget == null || this.slotWidget.getHandler() == null) {
            return this.sample.copy();
        }
        ItemStack stack = this.slotWidget.getHandler().getItem().copy();
        return stack.isEmpty() ? this.sample.copy() : stack;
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

    private static String wildcardTagIdentity(WildcardPatternTag tag) {
        if (tag == null) {
            return "empty";
        }
        return tag.kind() + ":"
                + (tag.itemPrefix() == null ? "" : tag.itemPrefix().name) + ":"
                + (tag.fluidKey() == null ? "" : tag.fluidKey().getResourceLocation()) + ":"
                + (tag.exactId() == null ? "" : tag.exactId());
    }

    @Override
    public void onSave() {
        if (this.slotWidget == null || this.amountEdit == null) {
            return;
        }
        Slot handler = this.slotWidget.getHandler();
        if (handler != null) {
            ItemStack stack = handler.getItem().copy();
            if (!stack.isEmpty()) {
                stack.setCount(1);
                this.sample = stack;
                if (stack.getItem() instanceof BucketItem bucketItem) {
                    CompoundTag stackTag = ItemStackData.readOrNull(stack);
                    if (stackTag != null && stackTag.contains(WildcardRowConversions.CARRIER_FLUID_KEY)) {
                        Fluid carrierFluid = BuiltInRegistries.FLUID.get(ResourceLocation.parse(stackTag.getString(WildcardRowConversions.CARRIER_FLUID_KEY)));
                        this.tag = WildcardPatternTag.exactFluid(carrierFluid);
                    } else {
                        this.tag = WildcardPatternTag.fromItem(stack.getItem());
                    }
                } else {
                    this.tag = WildcardPatternTag.fromItem(stack.getItem());
                }
            }
        }
        setAmountText(this.amountEdit.getCurrentString());
    }

    private FluidStack currentGhostFluid() {
        if ((this.tag.kind() != WildcardPatternTag.Kind.FLUID_KEY
                && this.tag.kind() != WildcardPatternTag.Kind.FLUID_EXACT) || this.sample.isEmpty()) {
            return FluidStack.EMPTY;
        }
        var drained = PhantomFluidWidget.drainFrom(this.sample);
        return drained == null ? FluidStack.EMPTY : drained;
    }

    private void acceptGhostFluid(FluidStack ghost) {
        if (ghost == null || ghost.isEmpty()) {
            return;
        }
        ItemStack bucket = DirectFluidIoComponent.makeFluidCarrierStack(ghost.getFluid(), FluidStackData.extraTag(ghost));
        this.sample = bucket.isEmpty() ? ItemStack.EMPTY : bucket;
        if (!bucket.isEmpty()) {
            CompoundTag bucketTag = ItemStackData.readOrNull(bucket);
            if (bucketTag != null && bucketTag.contains(WildcardRowConversions.CARRIER_FLUID_KEY)) {
                this.tag = WildcardPatternTag.exactFluid(ghost.getFluid());
            } else {
                this.tag = WildcardPatternTag.fromItem(bucket.getItem());
            }
        } else {
            this.tag = WildcardPatternTag.fluid(null);
        }
        syncSlotDisplay();
        // server-authoritative fluid sync: see SyncedPhantomSlotWidget.setFluidSyncReceiver in createUiLine().
        if (this.slotWidget != null) {
            this.slotWidget.syncFluidToServer(ghost.getFluid(),
                    FluidStackData.extraTag(ghost),
                    this.amount);
        }
    }

    private void syncSlotDisplay() {
        if (this.slotWidget == null) {
            return;
        }
        // upgraded to SyncedPhantomSlotWidget so this carrier-bucket update reaches the server slot too,
        // not only the client display.
        this.slotWidget.setItemAndSync(this.sample.copy());
    }

    private String currentKindLabel() {
        if (this.tag == WildcardPatternTag.EMPTY) {
            return WildcardTexts.tr("wildcard_pattern_reborn.ui.tag_empty_short");
        }
        return this.tag.displayName();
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

    public ItemStack sample() {
        return this.sample.copy();
    }

    public WildcardPatternTag tag() {
        return this.tag;
    }

    public long amount() {
        return this.amount;
    }
}
