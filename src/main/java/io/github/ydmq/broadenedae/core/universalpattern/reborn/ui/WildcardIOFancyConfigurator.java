package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceBorderTexture;
import com.lowdragmc.lowdraglib.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardPatternLogic;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.WildcardTexts;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoDirectIoComponent;
import io.github.ydmq.broadenedae.core.universalpattern.reborn.io.AutoTagIoComponent;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class WildcardIOFancyConfigurator implements IFancyUIProvider {
    private final WildcardPatternLogic logic;
    private final boolean input;
    private final Consumer<ItemStack> onSave;
    private WildcardComponentListGroup<WildcardIoComponent> componentList;

    public WildcardIOFancyConfigurator(WildcardPatternLogic logic, boolean input, Consumer<ItemStack> onSave) {
        this.logic = logic;
        this.input = input;
        this.onSave = onSave;
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget fancyWidget) {
        WidgetGroup root = new WidgetGroup(0, 0, 158, 180);
        this.componentList = new WildcardComponentListGroup<>(this.input ? this.logic.getInputs() : this.logic.getOutputs(),
                0, 8, 158);
        this.componentList.setLineStyle((index, line) -> line.addWidget(createDeleteButton(index)));

        root.addWidget(this.componentList);
        root.addWidget(createBottomButton("wildcard_pattern_reborn.ui.single_short", 18,
                click -> this.componentList.addComponent(AutoDirectIoComponent.empty())));
        root.addWidget(createBottomButton("wildcard_pattern_reborn.ui.tag_short", 61,
                click -> this.componentList.addComponent(AutoTagIoComponent.empty())));
        root.addWidget(createBottomButton("wildcard_pattern_reborn.ui.save_short", 104, click -> save()));
        return root;
    }

    @Override
    public IGuiTexture getTabIcon() {
        return new TextTexture(() -> this.input
                ? WildcardTexts.tr("wildcard_pattern_reborn.ui.input")
                : WildcardTexts.tr("wildcard_pattern_reborn.ui.output"));
    }

    @Override
    public Component getTitle() {
        return Component.translatable(this.input
                ? "wildcard_pattern_reborn.ui.input"
                : "wildcard_pattern_reborn.ui.output");
    }

    private ButtonWidget createBottomButton(String textKey, int x,
            Consumer<com.lowdragmc.lowdraglib.gui.util.ClickData> onClick) {
        return new ButtonWidget(x, 132, 36, 18,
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

    private void save() {
        var components = new ArrayList<>(this.componentList.getComponents());
        components.forEach(WildcardIoComponent::onSave);
        ItemStack updated = this.input ? this.logic.setInputs(components) : this.logic.setOutputs(components);
        this.onSave.accept(updated);
    }
}
