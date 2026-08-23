package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.lowdragmc.lowdraglib.gui.editor.ColorPattern;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardFilterComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.filter.FlagFilterComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.filter.MaterialFilterComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.filter.PropertyFilterComponent;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class WildcardFilterFancyConfigurator implements IFancyUIProvider {
    private final WildcardPatternLogic logic;
    private final Consumer<ItemStack> onSave;
    private WildcardComponentListGroup<WildcardFilterComponent> componentList;

    public WildcardFilterFancyConfigurator(WildcardPatternLogic logic, Consumer<ItemStack> onSave) {
        this.logic = logic;
        this.onSave = onSave;
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget fancyWidget) {
        WidgetGroup root = new WidgetGroup(0, 0, 158, 180);
        this.componentList = new WildcardComponentListGroup<>(this.logic.getFilters(), 0, 8, 158);
        this.componentList.setLineStyle((index, line) -> {
            line.addWidget(createDeleteButton(index));
            line.addWidget(createModeButton(index));
        });

        root.addWidget(this.componentList);
        root.addWidget(createBottomButton("wildcard_pattern_reborn.ui.material_short", 8,
                click -> this.componentList.addComponent(MaterialFilterComponent.empty())));
        root.addWidget(createBottomButton("wildcard_pattern_reborn.ui.property_short", 46,
                click -> this.componentList.addComponent(PropertyFilterComponent.empty())));
        root.addWidget(createBottomButton("wildcard_pattern_reborn.ui.flag_short", 84,
                click -> this.componentList.addComponent(FlagFilterComponent.empty())));
        root.addWidget(createBottomButton("wildcard_pattern_reborn.ui.save_short", 122, click -> save()));
        return root;
    }

    @Override
    public IGuiTexture getTabIcon() {
        return new ItemStackTexture(ChemicalHelper.get(TagPrefix.dust, GTMaterials.Aluminium));
    }

    @Override
    public Component getTitle() {
        return Component.translatable("wildcard_pattern_reborn.ui.filter");
    }

    private ButtonWidget createBottomButton(String textKey, int x,
            Consumer<com.lowdragmc.lowdraglib.gui.util.ClickData> onClick) {
        return new ButtonWidget(x, 132, 28, 18,
                new GuiTextureGroup(ResourceBorderTexture.BUTTON_COMMON.copy(),
                        new TextTexture(WildcardTexts.ts(textKey)).setDropShadow(false)),
                onClick);
    }

    private ButtonWidget createDeleteButton(int index) {
        ButtonWidget button = new ButtonWidget(98, 2, 18, 16, click -> this.componentList.removeComponent(index));
        button.setBackground(new IGuiTexture[] { GuiTextures.BUTTON, GuiTextures.CLOSE_ICON });
        button.setHoverTooltips(new Component[] { Component.translatable("wildcard_pattern_reborn.ui.delete") });
        return button;
    }

    private ButtonWidget createModeButton(int index) {
        WildcardFilterComponent component = this.componentList.getComponents().get(index);
        ButtonWidget button = new ButtonWidget(78, 2, 18, 16, click -> {
        });
        button.setOnPressCallback(click -> {
            component.setWhitelist(!component.isWhitelist());
            updateModeButton(button, component.isWhitelist());
        });
        updateModeButton(button, component.isWhitelist());
        return button;
    }

    private void updateModeButton(ButtonWidget button, boolean whitelist) {
        button.setBackground(new IGuiTexture[] {
                GuiTextures.BUTTON,
                new TextTexture(whitelist ? "W" : "B")
                        .setColor(ColorPattern.DARK_GRAY.color)
                        .setDropShadow(false)
        });
        button.setHoverTooltips(whitelist
                ? new Component[] { Component.translatable("wildcard_pattern_reborn.ui.to_blacklist") }
                : new Component[] { Component.translatable("wildcard_pattern_reborn.ui.to_whitelist") });
    }

    private void save() {
        var components = new ArrayList<>(this.componentList.getComponents());
        components.forEach(WildcardFilterComponent::onSave);
        ItemStack updated = this.logic.setFilters(components);
        this.onSave.accept(updated);
    }
}
