package io.github.ydmq.broadenedae.core.universalpattern.reborn.filter;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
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

public final class PropertyFilterComponent implements WildcardFilterComponent {
    private static final IGuiTexture GROUP_BG_WHITE = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.YELLOW.color);
    private static final IGuiTexture GROUP_BG_BLACK = ResourceBorderTexture.BUTTON_COMMON.copy()
            .setColor(ColorPattern.ORANGE.color);
    private static final PropertyKey<?>[] ALL_PROPERTY_KEYS = new PropertyKey[] {
            PropertyKey.EMPTY, PropertyKey.BLAST, PropertyKey.ALLOY_BLAST, PropertyKey.DUST, PropertyKey.FLUID_PIPE,
            PropertyKey.FLUID, PropertyKey.GEM, PropertyKey.INGOT, PropertyKey.POLYMER, PropertyKey.ITEM_PIPE,
            PropertyKey.ORE, PropertyKey.TOOL, PropertyKey.ROTOR, PropertyKey.WIRE, PropertyKey.WOOD,
            PropertyKey.HAZARD
    };

    private Material example;
    private PropertyKey<?> property;
    private boolean whitelist;
    private TextFieldWidget exampleEdit;
    private TextFieldWidget propertyEdit;
    private Widget bg;

    public PropertyFilterComponent(PropertyKey<?> property, Material example, boolean whitelist) {
        this.property = property == null ? PropertyKey.EMPTY : property;
        this.example = example == null ? GTMaterials.NULL : example;
        this.whitelist = whitelist;
    }

    public static PropertyFilterComponent empty() {
        return new PropertyFilterComponent(PropertyKey.EMPTY, GTMaterials.NULL, false);
    }

    @Override
    public String typeId() {
        return "property";
    }

    @Override
    public CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString("mode", this.whitelist ? "whitelist" : "blacklist");
        tag.putString("example", this.example.getResourceLocation().toString());
        tag.putString("property", this.property.toString());
        return tag;
    }

    public static PropertyFilterComponent deserialize(CompoundTag tag) {
        Material material = GTCEuAPI.materialManager.getMaterial(tag.getString("example"));
        return new PropertyFilterComponent(getPropertyByName(tag.getString("property")), material,
                !"blacklist".equals(tag.getString("mode")));
    }

    @Override
    public boolean test(Material material) {
        return this.whitelist == material.hasProperty(this.property);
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
        this.propertyEdit = new LazyTextFieldWidget(50, 5, 20, 15, this::currentPropertyText, this::updateProperty);
        this.propertyEdit.setCurrentString(currentPropertyText());
        group.addWidget(new LabelWidget(4, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.material_short")));
        group.addWidget(this.exampleEdit);
        group.addWidget(new LabelWidget(42, 7, WildcardTexts.tr("wildcard_pattern_reborn.ui.property_short")));
        group.addWidget(this.propertyEdit);
    }

    @Override
    public void onSave() {
        if (this.exampleEdit != null) {
            setExampleText(this.exampleEdit.getCurrentString());
        }
        if (this.propertyEdit != null) {
            updateProperty(this.propertyEdit.getCurrentString());
        }
    }

    private static PropertyKey<?> getPropertyByName(String propertyName) {
        for (PropertyKey<?> key : ALL_PROPERTY_KEYS) {
            if (key.toString().equalsIgnoreCase(propertyName)) {
                return key;
            }
        }
        return PropertyKey.EMPTY;
    }

    private String currentExampleText() {
        return this.example == null || this.example == GTMaterials.NULL
                ? ""
                : this.example.getResourceLocation().getPath();
    }

    private String currentPropertyText() {
        return this.property == null || this.property == PropertyKey.EMPTY ? "" : this.property.toString();
    }

    private void setExampleText(String raw) {
        if (raw == null || raw.isBlank()) {
            this.example = GTMaterials.NULL;
            return;
        }
        Material resolved = GTCEuAPI.materialManager.getMaterial(raw.trim());
        this.example = resolved == null ? GTMaterials.NULL : resolved;
    }

    private void updateProperty(String propertyName) {
        this.property = propertyName == null || propertyName.isBlank()
                ? PropertyKey.EMPTY
                : getPropertyByName(propertyName.trim());
    }
}
