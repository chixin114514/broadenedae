package io.github.ydmq.broadenedae.core.universalpattern.reborn.io;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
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
import org.jetbrains.annotations.Nullable;

public final class GtItemPrefixIoComponent implements WildcardIoComponent {
    private static final IGuiTexture GROUP_BG = ResourceBorderTexture.BUTTON_COMMON.copy().setColor(ColorPattern.PURPLE.color);

    private TagPrefix prefix;
    private long amount;
    private TextFieldWidget prefixEdit;
    private TextFieldWidget amountEdit;

    public GtItemPrefixIoComponent(@Nullable TagPrefix prefix, long amount) {
        this.prefix = prefix == null ? WildcardPatternTag.ITEM_NULL : prefix;
        this.amount = Math.max(1L, amount);
    }

    public static GtItemPrefixIoComponent empty() {
        return new GtItemPrefixIoComponent(WildcardPatternTag.ITEM_NULL, 1L);
    }

    @Override
    public String typeId() {
        return "gt_item_prefix";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString("prefix", this.prefix.name);
        tag.putLong("amount", this.amount);
        return tag;
    }

    public static GtItemPrefixIoComponent deserialize(CompoundTag tag) {
        return new GtItemPrefixIoComponent(TagPrefix.get(tag.getString("prefix")), tag.getLong("amount"));
    }

    @Override
    public boolean dependsOnMaterial() {
        return true;
    }

    @Override
    public @Nullable GenericStack apply(Material material) {
        if (this.prefix == null || this.prefix == WildcardPatternTag.ITEM_NULL) {
            return null;
        }
        return WildcardPatternTag.item(this.prefix).toGenericStack(material, this.amount);
    }

    @Override
    public void createUiLine(WidgetGroup group) {
        group.addWidget(new Widget(0, 0, 92, 20).setBackground(GROUP_BG));
        this.prefixEdit = new LazyTextFieldWidget(20, 5, 32, 15, this::currentPrefixText, this::setPrefixText);
        this.prefixEdit.setCurrentString(currentPrefixText());
        this.amountEdit = new LazyTextFieldWidget(62, 5, 18, 15, () -> Long.toString(this.amount), this::setAmountText);
        this.amountEdit.setNumbersOnly(1, Integer.MAX_VALUE);
        this.amountEdit.setCurrentString(Long.toString(this.amount));
        this.amountEdit.setWheelDur(UniversalPatternConfig.wheelAmountAdjustDuration());
        group.addWidget(new LabelWidget(4, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.prefix_short")));
        group.addWidget(this.prefixEdit);
        group.addWidget(new LabelWidget(56, 7, "x"));
        group.addWidget(this.amountEdit);
    }

    @Override
    public String draftIdentity() {
        return typeId() + ":prefix=" + currentPrefixDraftText() + ":amount=" + currentAmountText();
    }

    private String currentPrefixDraftText() {
        return this.prefixEdit == null ? currentPrefixText() : this.prefixEdit.getCurrentString();
    }

    private String currentAmountText() {
        return this.amountEdit == null ? Long.toString(this.amount) : this.amountEdit.getCurrentString();
    }

    @Override
    public void onSave() {
        if (this.prefixEdit == null || this.amountEdit == null) {
            return;
        }
        setPrefixText(this.prefixEdit.getCurrentString());
        setAmountText(this.amountEdit.getCurrentString());
    }

    private String currentPrefixText() {
        return this.prefix == null || this.prefix == WildcardPatternTag.ITEM_NULL ? "" : this.prefix.name;
    }

    private void setPrefixText(String raw) {
        if (raw == null || raw.isBlank()) {
            this.prefix = WildcardPatternTag.ITEM_NULL;
            return;
        }
        TagPrefix resolved = TagPrefix.get(raw.trim());
        this.prefix = resolved == null ? WildcardPatternTag.ITEM_NULL : resolved;
    }

    private void setAmountText(String raw) {
        try {
            this.amount = Math.max(1L, Long.parseLong(raw));
        } catch (NumberFormatException ignored) {
            this.amount = 1L;
        }
    }

    public @Nullable TagPrefix prefix() {
        return this.prefix;
    }

    public long amount() {
        return this.amount;
    }
}
