package io.github.ydmq.broadenedae.core.universalpattern.reborn.filter;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlag;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.lowdragmc.lowdraglib.gui.editor.ColorPattern;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardFilterComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.ui.LazyTextFieldWidget;
import net.minecraft.nbt.CompoundTag;

public final class FlagFilterComponent implements WildcardFilterComponent {
    private static final IGuiTexture GROUP_BG_WHITE = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.PINK.color);
    private static final IGuiTexture GROUP_BG_BLACK = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.PURPLE.color);

    private Material example;
    private MaterialFlag flag;
    private boolean whitelist;
    private TextFieldWidget exampleEdit;
    private TextFieldWidget flagEdit;
    private Widget bg;

    public FlagFilterComponent(MaterialFlag flag, Material example, boolean whitelist) {
        this.flag = flag;
        this.example = example == null ? GTMaterials.NULL : example;
        this.whitelist = whitelist;
    }

    public static FlagFilterComponent empty() {
        return new FlagFilterComponent(null, GTMaterials.NULL, false);
    }

    @Override
    public String typeId() {
        return "flag";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString("mode", this.whitelist ? "whitelist" : "blacklist");
        tag.putString("example", this.example.getResourceLocation().toString());
        if (this.flag != null) {
            tag.putString("flag", this.flag.toString());
        }
        return tag;
    }

    public static FlagFilterComponent deserialize(CompoundTag tag) {
        Material material = GTCEuAPI.materialManager.getMaterial(tag.getString("example"));
        MaterialFlag flag = null;
        String name = tag.getString("flag");
        if (!name.isEmpty()) {
            flag = MaterialFlag.getByName(name);
        }
        return new FlagFilterComponent(flag, material, !"blacklist".equals(tag.getString("mode")));
    }

    @Override
    public boolean test(Material material) {
        return this.flag == null || this.whitelist == material.hasFlag(this.flag);
    }

    @Override
    public boolean isWhitelist() {
        return this.whitelist;
    }

    @Override
    public void setWhitelist(boolean whitelist) {
        this.whitelist = whitelist;
        if (this.bg != null) {
            this.bg.setBackground(whitelist ? GROUP_BG_WHITE : GROUP_BG_BLACK);
        }
    }

    @Override
    public void createUiLine(WidgetGroup group) {
        this.bg = new Widget(0, 0, 80, 20).setBackground(this.whitelist ? GROUP_BG_WHITE : GROUP_BG_BLACK);
        group.addWidget(this.bg);
        this.exampleEdit = new LazyTextFieldWidget(18, 5, 22, 15, this::currentExampleText, this::setExampleText);
        this.exampleEdit.setCurrentString(currentExampleText());
        this.flagEdit = new LazyTextFieldWidget(50, 5, 20, 15, this::currentFlagText, this::updateFlag);
        this.flagEdit.setCurrentString(currentFlagText());
        group.addWidget(new LabelWidget(4, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.material_short")));
        group.addWidget(this.exampleEdit);
        group.addWidget(new LabelWidget(42, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.flag_short")));
        group.addWidget(this.flagEdit);
    }

    @Override
    public void onSave() {
        if (this.exampleEdit != null) {
            setExampleText(this.exampleEdit.getCurrentString());
        }
        if (this.flagEdit != null) {
            updateFlag(this.flagEdit.getCurrentString());
        }
    }

    private String currentExampleText() {
        return this.example == null || this.example == GTMaterials.NULL
                ? ""
                : this.example.getResourceLocation().getPath();
    }

    private String currentFlagText() {
        return this.flag == null ? "" : this.flag.toString();
    }

    private void setExampleText(String raw) {
        if (raw == null || raw.isBlank()) {
            this.example = GTMaterials.NULL;
            return;
        }
        Material resolved = GTCEuAPI.materialManager.getMaterial(raw.trim());
        this.example = resolved == null ? GTMaterials.NULL : resolved;
    }

    private void updateFlag(String flagName) {
        this.flag = flagName == null || flagName.isBlank() ? null : MaterialFlag.getByName(flagName.trim());
    }
}
