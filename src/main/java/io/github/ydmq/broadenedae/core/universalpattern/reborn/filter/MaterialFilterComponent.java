package io.github.ydmq.broadenedae.core.universalpattern.reborn.filter;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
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

public final class MaterialFilterComponent implements WildcardFilterComponent {
    private static final IGuiTexture GROUP_BG_WHITE = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.LIGHT_BLUE.color);
    private static final IGuiTexture GROUP_BG_BLACK = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.BLUE.color);

    private Material material;
    private boolean whitelist;
    private TextFieldWidget materialEdit;
    private Widget bg;

    public MaterialFilterComponent(Material material, boolean whitelist) {
        this.material = material == null ? GTMaterials.NULL : material;
        this.whitelist = whitelist;
    }

    public static MaterialFilterComponent empty() {
        return new MaterialFilterComponent(GTMaterials.NULL, false);
    }

    @Override
    public String typeId() {
        return "material";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString("mode", this.whitelist ? "whitelist" : "blacklist");
        tag.putString("material", this.material.getResourceLocation().toString());
        return tag;
    }

    public static MaterialFilterComponent deserialize(CompoundTag tag) {
        Material material = GTCEuAPI.materialManager.getMaterial(tag.getString("material"));
        return new MaterialFilterComponent(material, !"blacklist".equals(tag.getString("mode")));
    }

    @Override
    public boolean test(Material material) {
        return this.whitelist == (this.material == material);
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
        this.materialEdit = new LazyTextFieldWidget(18, 5, 52, 15, this::currentMaterialText, this::setMaterialText);
        this.materialEdit.setCurrentString(currentMaterialText());
        group.addWidget(new LabelWidget(4, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.material_short")));
        group.addWidget(this.materialEdit);
    }

    @Override
    public void onSave() {
        if (this.materialEdit != null) {
            setMaterialText(this.materialEdit.getCurrentString());
        }
    }

    private String currentMaterialText() {
        return this.material == null || this.material == GTMaterials.NULL
                ? ""
                : this.material.getResourceLocation().getPath();
    }

    private void setMaterialText(String raw) {
        if (raw == null || raw.isBlank()) {
            this.material = GTMaterials.NULL;
            return;
        }
        Material resolved = GTCEuAPI.materialManager.getMaterial(raw.trim());
        this.material = resolved == null ? GTMaterials.NULL : resolved;
    }
}
