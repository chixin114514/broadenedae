package io.github.ydmq.broadenedae.core.universalpattern.reborn.io;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.lowdragmc.lowdraglib.gui.editor.ColorPattern;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternTag;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.LazyTextFieldWidget;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public final class GtFluidKeyIoComponent implements WildcardIoComponent {
    private static final IGuiTexture GROUP_BG = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.LIGHT_BLUE.color);

    private FluidStorageKey fluidKey;
    private long amount;
    private TextFieldWidget fluidKeyEdit;
    private TextFieldWidget amountEdit;

    public GtFluidKeyIoComponent(@Nullable FluidStorageKey fluidKey, long amount) {
        this.fluidKey = fluidKey == null ? FluidStorageKeys.LIQUID : fluidKey;
        this.amount = Math.max(1L, amount);
    }

    public static GtFluidKeyIoComponent empty() {
        return new GtFluidKeyIoComponent(FluidStorageKeys.LIQUID, 1000L);
    }

    @Override
    public String typeId() {
        return "gt_fluid_key";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString("fluid_key", this.fluidKey.getResourceLocation().toString());
        tag.putLong("amount", this.amount);
        return tag;
    }

    public static GtFluidKeyIoComponent deserialize(CompoundTag tag) {
        return new GtFluidKeyIoComponent(
                FluidStorageKey.getByName(new ResourceLocation(tag.getString("fluid_key"))),
                tag.getLong("amount"));
    }

    @Override
    public boolean dependsOnMaterial() {
        return true;
    }

    @Override
    public @Nullable GenericStack apply(Material material) {
        return WildcardPatternTag.fluid(this.fluidKey).toGenericStack(material, this.amount);
    }

    @Override
    public void createUiLine(WidgetGroup group) {
        group.addWidget(new Widget(0, 0, 92, 20).setBackground(GROUP_BG));
        this.fluidKeyEdit = new LazyTextFieldWidget(20, 5, 32, 15, this::currentFluidKeyText, this::setFluidKeyText);
        this.fluidKeyEdit.setCurrentString(currentFluidKeyText());
        this.amountEdit = new LazyTextFieldWidget(62, 5, 18, 15, () -> Long.toString(this.amount), this::setAmountText);
        this.amountEdit.setNumbersOnly(1, Integer.MAX_VALUE);
        this.amountEdit.setCurrentString(Long.toString(this.amount));
        this.amountEdit.setWheelDur(UniversalPatternConfig.wheelAmountAdjustDuration());
        group.addWidget(new LabelWidget(4, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.fluid_key_short")));
        group.addWidget(this.fluidKeyEdit);
        group.addWidget(new LabelWidget(56, 7, "m"));
        group.addWidget(this.amountEdit);
    }

    @Override
    public String draftIdentity() {
        return typeId() + ":fluid_key=" + currentFluidKeyDraftText() + ":amount=" + currentAmountText();
    }

    private String currentFluidKeyDraftText() {
        return this.fluidKeyEdit == null ? currentFluidKeyText() : this.fluidKeyEdit.getCurrentString();
    }

    private String currentAmountText() {
        return this.amountEdit == null ? Long.toString(this.amount) : this.amountEdit.getCurrentString();
    }

    @Override
    public void onSave() {
        if (this.fluidKeyEdit == null || this.amountEdit == null) {
            return;
        }
        setFluidKeyText(this.fluidKeyEdit.getCurrentString());
        setAmountText(this.amountEdit.getCurrentString());
    }

    private String currentFluidKeyText() {
        if (this.fluidKey == null || this.fluidKey == FluidStorageKeys.LIQUID) {
            return "liquid";
        }
        return this.fluidKey.getResourceLocation().getPath();
    }

    private void setFluidKeyText(String raw) {
        if (raw == null || raw.isBlank() || "liquid".equalsIgnoreCase(raw.trim())) {
            this.fluidKey = FluidStorageKeys.LIQUID;
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(raw.trim());
        FluidStorageKey resolved = id == null ? null : FluidStorageKey.getByName(id);
        this.fluidKey = resolved == null ? FluidStorageKeys.LIQUID : resolved;
    }

    private void setAmountText(String raw) {
        try {
            this.amount = Math.max(1L, Long.parseLong(raw));
        } catch (NumberFormatException ignored) {
            this.amount = 1000L;
        }
    }
}
